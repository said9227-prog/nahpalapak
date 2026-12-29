package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ExpiryEvaluator
import com.example.data.local.ProductListItem
import com.example.search.RankedProductMatch
import com.example.search.SearchMatchField
import com.example.search.StrengthMatchKind
import com.example.ui.components.DosageFormFilterPickerDialog
import com.example.ui.components.ImageZoomViewerDialog
import com.example.ui.components.OriginFilterPickerDialog
import com.example.ui.components.ProductInventoryCard
import com.example.ui.components.ProductShareSheet
import com.example.ui.components.SearchSupplierGroupHeader
import com.example.ui.components.SmartSelectionFilterSheet
import com.example.ui.components.SupplierPickerDialog
import com.example.ui.viewmodel.NahbalViewModel

@Composable
fun InventoryScreen(
    viewModel: NahbalViewModel,
    onAddProduct: () -> Unit,
    onOpenProductDetail: (Long) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMultiShareReview: () -> Unit,
    onOpenShareLists: () -> Unit,
    modifier: Modifier = Modifier
) {
    val products by viewModel.inventoryProducts.collectAsStateWithLifecycle()
    val smartSearchResult by viewModel.smartSearchResult.collectAsStateWithLifecycle()
    val advancedFilter by viewModel.advancedSearchFilter.collectAsStateWithLifecycle()
    val availableOrigins by viewModel.availableOriginFilters.collectAsStateWithLifecycle()
    val availableDosageFormFilters by viewModel.availableDosageFormFilters.collectAsStateWithLifecycle()
    val selectedOrigin by viewModel.inventoryOriginFilter.collectAsStateWithLifecycle()
    val selectedDosageForm by viewModel.inventoryDosageFormFilter.collectAsStateWithLifecycle()
    val groupSearchBySupplier by viewModel.groupSearchBySupplier.collectAsStateWithLifecycle()
    val searchVisibleLimit by viewModel.searchVisibleLimit.collectAsStateWithLifecycle()

    val selectionProducts by viewModel.selectionFilteredProducts.collectAsStateWithLifecycle()
    val suppliers by viewModel.allSuppliers.collectAsStateWithLifecycle()
    val dosageForms by viewModel.availableDosageFormsInInventory.collectAsStateWithLifecycle()
    val smartFilter by viewModel.smartFilter.collectAsStateWithLifecycle()
    val savedLists by viewModel.savedShareLists.collectAsStateWithLifecycle()
    val selectedSupplierId by viewModel.inventorySupplierFilter.collectAsStateWithLifecycle()
    val selectionSupplierId by viewModel.selectionSupplierFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.inventorySearchQuery.collectAsStateWithLifecycle()
    val selectionSearchQuery by viewModel.selectionSearchQuery.collectAsStateWithLifecycle()
    val alertSettings by viewModel.alertSettings.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val summary by viewModel.expirySummary.collectAsStateWithLifecycle()
    val isDarkMode by viewModel.isDarkMode.collectAsStateWithLifecycle()

    val isSelectionMode by viewModel.isSelectionMode.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedProductIds.collectAsStateWithLifecycle()
    val shareBundle by viewModel.selectedShareBundle.collectAsStateWithLifecycle()

    var showSupplierFilterDialog by remember { mutableStateOf(false) }
    var showOriginFilterDialog by remember { mutableStateOf(false) }
    var showDosageFilterDialog by remember { mutableStateOf(false) }
    var showSmartFilterSheet by remember { mutableStateOf(false) }
    var zoomedProduct by remember { mutableStateOf<ProductListItem?>(null) }
    var shareTargetProduct by remember { mutableStateOf<ProductListItem?>(null) }

    val activeList = if (isSelectionMode) selectionProducts else products
    val showGroupedSearch = !isSelectionMode && groupSearchBySupplier &&
        (searchQuery.isNotBlank() || selectedOrigin != null || selectedDosageForm != null)

    val selectedSupplierName = remember(suppliers, selectedSupplierId) {
        if (selectedSupplierId == null) "جميع الموردين"
        else suppliers.firstOrNull { it.id == selectedSupplierId }?.name ?: "جميع الموردين"
    }

    // Back press exits selection mode gracefully instead of leaving the app
    BackHandler(enabled = isSelectionMode) {
        viewModel.exitSelectionMode(clearSelections = true)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header Area — switches smoothly between Normal Mode & Multi-Select Mode
            Surface(
                color = if (isSelectionMode) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                tonalElevation = if (isSelectionMode) 2.dp else 1.dp,
                shadowElevation = 0.dp
            ) {
                if (isSelectionMode) {
                    SelectionModeHeader(
                        selectedCount = shareBundle.totalProducts,
                        selectedSuppliersCount = shareBundle.totalSuppliers,
                        searchQuery = selectionSearchQuery,
                        onSearchQueryChange = viewModel::setSelectionSearchQuery,
                        activeSmartFilterCount = smartFilter.activeFilterCount,
                        onOpenSmartFilters = { showSmartFilterSheet = true },
                        suppliers = suppliers.map { it.id to it.name },
                        selectedSupplierFilter = selectionSupplierId,
                        onSelectSupplierFilter = viewModel::setSelectionSupplierFilter,
                        onBulkSelectCurrentSupplier = { sid -> viewModel.selectAllBySupplier(sid) },
                        visibleCount = selectionProducts.size,
                        onSelectAllVisible = viewModel::selectAllCurrentSelectionResults,
                        onSelectAllInventory = viewModel::selectAllProductsInInventory,
                        onClearAllSelections = viewModel::clearAllSelections,
                        onCloseSelectionMode = { viewModel.exitSelectionMode(clearSelections = true) }
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "نهبل فارما",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (products.isEmpty()) {
                                        "إدارة الأصناف والمخزون"
                                    } else {
                                        "${products.size} صنف • منتهية: ${summary.expiredCount} • قريبة: ${summary.approachingCount + summary.urgentCount}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Direct Light/Dark mode toggle icon beside the notifications bell
                                IconButton(
                                    onClick = viewModel::toggleDarkMode,
                                    modifier = Modifier.testTag("inventory_theme_toggle_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isDarkMode) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                        contentDescription = if (isDarkMode) "التبديل إلى الوضع النهاري" else "التبديل إلى الوضع الليلي",
                                        tint = if (isDarkMode) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = onOpenNotifications,
                                    modifier = Modifier.testTag("inventory_notifications_btn")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (unreadCount > 0) {
                                                Badge { Text(if (unreadCount > 99) "99+" else "$unreadCount") }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Notifications,
                                            contentDescription = "مركز التنبيهات"
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onOpenSettings,
                                    modifier = Modifier.testTag("inventory_settings_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = "الإعدادات وتنبيهات الصلاحية"
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Advanced Smart Pharmaceutical Search Area (3 linked controls: Search + Country of Origin + Dosage Form)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
                            border = BorderStroke(
                                1.dp,
                                if (searchQuery.isNotBlank()) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp)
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
                                    tint = if (searchQuery.isNotBlank()) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "ابحث بالصنف أو المادة العلمية أو التركيز (Ceftriaxone 1g)...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = viewModel::setInventorySearchQuery,
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("inventory_search_input")
                                    )
                                }
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { viewModel.setInventorySearchQuery("") },
                                        modifier = Modifier.testTag("inventory_search_clear")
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

                        Spacer(modifier = Modifier.height(7.dp))

                        // Horizontally scrollable linked dropdown filters: Origin | Dosage Form | Supplier | Clear
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AdvancedFilterDropdownButton(
                                icon = Icons.Outlined.Public,
                                label = selectedOrigin?.displayLabel ?: "بلد المنشأ",
                                isActive = selectedOrigin != null,
                                testTag = "inventory_origin_filter",
                                onClick = { showOriginFilterDialog = true }
                            )
                            AdvancedFilterDropdownButton(
                                icon = Icons.Outlined.Medication,
                                label = selectedDosageForm?.nameAr ?: "الشكل الصيدلاني",
                                isActive = selectedDosageForm != null,
                                testTag = "inventory_dosage_filter",
                                onClick = { showDosageFilterDialog = true }
                            )
                            AdvancedFilterDropdownButton(
                                icon = Icons.Outlined.Business,
                                label = if (selectedSupplierId != null) selectedSupplierName else "جميع الموردين",
                                isActive = selectedSupplierId != null,
                                testTag = "inventory_supplier_filter",
                                onClick = { showSupplierFilterDialog = true }
                            )
                            if (advancedFilter.hasActiveFilter) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clickable { viewModel.clearAllInventoryFilters() }
                                        .testTag("inventory_clear_all_filters_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "مسح الفلاتر",
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "مسح الفلاتر",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // Compact Multi-Select Share & Saved Share Lists action row
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable { viewModel.enterSelectionMode() }
                                    .testTag("inventory_start_selection_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckBox,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "تحديد للمشاركة",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable { onOpenShareLists() }
                                    .testTag("inventory_open_share_lists_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PlaylistAddCheck,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (savedLists.isNotEmpty()) "قوائم المشاركة (${savedLists.size})" else "قوائم المشاركة",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Main Product Cards Area (grouped by supplier during smart search)
            if (!isSelectionMode && advancedFilter.hasActiveFilter && !smartSearchResult.isEmpty) {
                SearchResultsSummaryStrip(
                    totalMatches = smartSearchResult.totalMatches,
                    totalSuppliers = smartSearchResult.totalSuppliers,
                    groupedBySupplier = groupSearchBySupplier,
                    onToggleGrouped = viewModel::setGroupSearchBySupplier
                )
            }

            if (activeList.isEmpty()) {
                val hasActiveFilters = if (isSelectionMode) {
                    selectionSearchQuery.isNotBlank() || selectionSupplierId != null
                } else {
                    advancedFilter.hasActiveFilter
                }
                EmptyInventoryState(
                    hasFilters = hasActiveFilters,
                    isSelectionMode = isSelectionMode,
                    onClearFilters = {
                        if (isSelectionMode) {
                            viewModel.setSelectionSearchQuery("")
                            viewModel.setSelectionSupplierFilter(null)
                        } else {
                            viewModel.clearAllInventoryFilters()
                        }
                    },
                    onAddProduct = onAddProduct,
                    modifier = Modifier.weight(1f)
                )
            } else if (showGroupedSearch) {
                // Grouped by Supplier view — displays every supplier carrying the matched medicine & its own price
                val allMatchesCount = smartSearchResult.totalMatches
                var emitted = 0
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    for (group in smartSearchResult.supplierGroups) {
                        if (emitted >= searchVisibleLimit) break
                        val remaining = (searchVisibleLimit - emitted).coerceAtLeast(0)
                        val groupSlice = group.matches.take(remaining)
                        if (groupSlice.isEmpty()) break
                        emitted += groupSlice.size

                        item(key = "search_grp_hdr_${group.supplierId}") {
                            SearchSupplierGroupHeader(
                                group = group,
                                onOpenSupplierProducts = {
                                    viewModel.setInventorySupplierFilter(group.supplierId)
                                }
                            )
                        }
                        items(groupSlice, key = { "srch_${group.supplierId}_${it.item.product.id}" }) { match ->
                            val item = match.item
                            val evaluation = remember(item.product.expiryDateEpochDay, alertSettings) {
                                ExpiryEvaluator.evaluate(item.product.expiryDateEpochDay, alertSettings)
                            }
                            ProductInventoryCard(
                                item = item,
                                evaluation = evaluation,
                                selectionMode = false,
                                isSelected = false,
                                matchBadgeText = buildMatchBadgeLabel(match, searchQuery.isNotBlank()),
                                onClick = { onOpenProductDetail(item.product.id) },
                                onLongClick = { viewModel.enterSelectionMode(initialProductId = item.product.id) },
                                onImageClick = {
                                    if (!item.product.imagePath.isNullOrBlank() || !item.product.thumbnailPath.isNullOrBlank()) {
                                        zoomedProduct = item
                                    }
                                },
                                onShareClick = { shareTargetProduct = item }
                            )
                        }
                    }

                    if (allMatchesCount > searchVisibleLimit) {
                        item(key = "load_more_grouped") {
                            OutlinedButton(
                                onClick = viewModel::loadMoreSearchResults,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("search_load_more_btn")
                            ) {
                                Text("عرض المزيد من النتائج (${allMatchesCount - searchVisibleLimit} متبقية)")
                            }
                        }
                    }
                }
            } else {
                val visibleItems = remember(activeList, searchVisibleLimit, isSelectionMode) {
                    if (isSelectionMode) activeList else activeList.take(searchVisibleLimit)
                }
                val matchMap = remember(smartSearchResult, isSelectionMode, searchQuery) {
                    if (isSelectionMode || searchQuery.isBlank()) emptyMap()
                    else smartSearchResult.rankedItems.associateBy { it.item.product.id }
                }
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 10.dp,
                        bottom = if (isSelectionMode) 156.dp else 92.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visibleItems, key = { it.product.id }) { item ->
                        val evaluation = remember(item.product.expiryDateEpochDay, alertSettings) {
                            ExpiryEvaluator.evaluate(item.product.expiryDateEpochDay, alertSettings)
                        }
                        val isSelected = item.product.id in selectedIds
                        val badge = matchMap[item.product.id]?.let { buildMatchBadgeLabel(it, true) }
                        ProductInventoryCard(
                            item = item,
                            evaluation = evaluation,
                            selectionMode = isSelectionMode,
                            isSelected = isSelected,
                            matchBadgeText = badge,
                            onClick = {
                                if (isSelectionMode) {
                                    viewModel.toggleProductSelection(item.product.id)
                                } else {
                                    onOpenProductDetail(item.product.id)
                                }
                            },
                            onLongClick = {
                                if (!isSelectionMode) {
                                    viewModel.enterSelectionMode(initialProductId = item.product.id)
                                } else {
                                    viewModel.toggleProductSelection(item.product.id)
                                }
                            },
                            onImageClick = {
                                if (!isSelectionMode && (!item.product.imagePath.isNullOrBlank() || !item.product.thumbnailPath.isNullOrBlank())) {
                                    zoomedProduct = item
                                }
                            },
                            onShareClick = if (isSelectionMode) null else ({ shareTargetProduct = item })
                        )
                    }

                    if (!isSelectionMode && activeList.size > searchVisibleLimit) {
                        item(key = "load_more_flat") {
                            OutlinedButton(
                                onClick = viewModel::loadMoreSearchResults,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("search_load_more_btn")
                            ) {
                                Text("عرض المزيد (${activeList.size - searchVisibleLimit} صنف متبقٍ)")
                            }
                        }
                    }
                }
            }
        }

        // Standard FAB only when NOT in selection mode
        if (!isSelectionMode) {
            ExtendedFloatingActionButton(
                onClick = onAddProduct,
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("إضافة صنف") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("add_product_fab")
            )
        }

        // Persistent Bottom Selection Action Bar during Selection Mode
        AnimatedVisibility(
            visible = isSelectionMode,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            SelectionBottomBar(
                selectedCount = shareBundle.totalProducts,
                suppliersCount = shareBundle.totalSuppliers,
                onViewSelected = onOpenMultiShareReview,
                onClearSelection = viewModel::clearAllSelections,
                onContinueShare = onOpenMultiShareReview
            )
        }
    }

    if (showSupplierFilterDialog) {
        SupplierPickerDialog(
            suppliers = suppliers,
            selectedSupplierId = selectedSupplierId,
            includeAllOption = true,
            onSelect = { viewModel.setInventorySupplierFilter(it) },
            onDismiss = { showSupplierFilterDialog = false }
        )
    }

    if (showOriginFilterDialog) {
        OriginFilterPickerDialog(
            availableOrigins = availableOrigins,
            selectedOrigin = selectedOrigin,
            onSelect = viewModel::setInventoryOriginFilter,
            onDismiss = { showOriginFilterDialog = false }
        )
    }

    if (showDosageFilterDialog) {
        DosageFormFilterPickerDialog(
            availableForms = availableDosageFormFilters,
            selectedForm = selectedDosageForm,
            onSelect = viewModel::setInventoryDosageFormFilter,
            onDismiss = { showDosageFilterDialog = false }
        )
    }

    zoomedProduct?.let { item ->
        ImageZoomViewerDialog(
            imagePath = item.product.imagePath,
            fallbackThumbnailPath = item.product.thumbnailPath,
            title = item.product.nameAr.ifBlank { item.product.nameEn },
            onDismiss = { zoomedProduct = null }
        )
    }

    if (showSmartFilterSheet) {
        SmartSelectionFilterSheet(
            currentFilter = smartFilter,
            suppliers = suppliers,
            dosageForms = dosageForms,
            onApplyFilter = { next -> viewModel.updateSmartFilter { next } },
            onResetFilters = viewModel::resetSmartFilters,
            onBulkSelectSupplier = viewModel::selectAllBySupplier,
            onBulkSelectDosageForm = viewModel::selectAllByDosageForm,
            onBulkSelectExpiry = viewModel::selectAllByExpiryWindow,
            onBulkSelectPriceRange = viewModel::selectAllByPriceRange,
            onDismiss = { showSmartFilterSheet = false }
        )
    }

    shareTargetProduct?.let { item ->
        ProductShareSheet(
            item = item,
            settings = alertSettings,
            mediaStorage = viewModel.mediaStorage,
            onFeedback = { viewModel.showFeedback(it, isError = true) },
            onDismiss = { shareTargetProduct = null }
        )
    }
}

@Composable
private fun SelectionModeHeader(
    selectedCount: Int,
    selectedSuppliersCount: Int,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    activeSmartFilterCount: Int,
    onOpenSmartFilters: () -> Unit,
    suppliers: List<Pair<Long, String>>,
    selectedSupplierFilter: Long?,
    onSelectSupplierFilter: (Long?) -> Unit,
    onBulkSelectCurrentSupplier: (Long) -> Unit,
    visibleCount: Int,
    onSelectAllVisible: () -> Unit,
    onSelectAllInventory: () -> Unit,
    onClearAllSelections: () -> Unit,
    onCloseSelectionMode: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // Row 1: Close + Selected Summary Counter + Smart Filter Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(
                    onClick = onCloseSelectionMode,
                    modifier = Modifier.testTag("selection_exit_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "إنهاء وضع التحديد"
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column {
                    Text(
                        text = if (selectedCount == 0) {
                            "اختر الأصناف للمشاركة"
                        } else {
                            "تم تحديد $selectedCount صنف"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (selectedCount == 0) {
                            "يمكنك التحديد من مورد واحد أو عدة موردين"
                        } else {
                            "من $selectedSuppliersCount مورد • التحديد محفوظ أثناء البحث وتغيير المورد"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            OutlinedButton(
                onClick = onOpenSmartFilters,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("selection_smart_filters_btn")
            ) {
                Icon(Icons.Outlined.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (activeSmartFilterCount > 0) "فلاتر ($activeSmartFilterCount)" else "فلاتر ذكية")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Row 2: Dedicated multi-term instant search bar inside Selection Mode
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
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
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "بحث أو عدة أسماء مفصولة بفاصلة...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("selection_search_input")
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.testTag("selection_search_clear")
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

        Spacer(modifier = Modifier.height(6.dp))

        // Row 3: Horizontal supplier filter chips (switching NEVER drops prior selections)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = selectedSupplierFilter == null,
                onClick = { onSelectSupplierFilter(null) },
                label = { Text("جميع الموردين") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("selection_supplier_chip_all")
            )
            suppliers.forEach { (id, name) ->
                FilterChip(
                    selected = selectedSupplierFilter == id,
                    onClick = { onSelectSupplierFilter(id) },
                    label = {
                        Text(
                            text = name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("selection_supplier_chip_$id")
                )
            }
        }

        // Row 4: Bulk selection quick actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectedSupplierFilter != null) {
                TextButton(
                    onClick = { onBulkSelectCurrentSupplier(selectedSupplierFilter) },
                    modifier = Modifier.testTag("selection_select_current_supplier_btn")
                ) {
                    Icon(Icons.Outlined.Business, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("تحديد كل أصناف المورد")
                }
            }
            TextButton(
                onClick = onSelectAllVisible,
                enabled = visibleCount > 0,
                modifier = Modifier.testTag("selection_select_visible_btn")
            ) {
                Icon(Icons.Outlined.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    if (searchQuery.isNotBlank() || selectedSupplierFilter != null || activeSmartFilterCount > 0) {
                        "تحديد النتائج ($visibleCount)"
                    } else {
                        "تحديد المعروض ($visibleCount)"
                    }
                )
            }
            TextButton(
                onClick = onSelectAllInventory,
                modifier = Modifier.testTag("selection_select_all_btn")
            ) {
                Icon(Icons.Outlined.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("تحديد الكل")
            }
            if (selectedCount > 0) {
                TextButton(
                    onClick = onClearAllSelections,
                    modifier = Modifier.testTag("selection_clear_all_btn")
                ) {
                    Icon(
                        Icons.Outlined.DeleteSweep,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("إلغاء الكل", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun SelectionBottomBar(
    selectedCount: Int,
    suppliersCount: Int,
    onViewSelected: () -> Unit,
    onClearSelection: () -> Unit,
    onContinueShare: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$selectedCount صنف محدد • $suppliersCount مورد",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (suppliersCount > 1) {
                            "سيتم تنظيم المشاركة في مجموعات مستقلة لكل مورد"
                        } else if (suppliersCount == 1) {
                            "مشاركة منظمة تحت عنوان المورد الواحد"
                        } else {
                            "حدّد صنفًا واحدًا أو أكثر للمتابعة"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (selectedCount > 0) {
                    TextButton(
                        onClick = onClearSelection,
                        modifier = Modifier.testTag("selection_bar_clear_btn")
                    ) {
                        Text("إلغاء التحديد", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onViewSelected,
                    enabled = selectedCount > 0,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("selection_bar_view_btn")
                ) {
                    Text("عرض الأصناف المحددة", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onContinueShare,
                    enabled = selectedCount > 0,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("selection_bar_continue_btn")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("متابعة المشاركة", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun EmptyInventoryState(
    hasFilters: Boolean,
    isSelectionMode: Boolean,
    onClearFilters: () -> Unit,
    onAddProduct: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_inventory_1798098100489)
    } else {
        null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AsyncImage(
            model = R.drawable.img_empty_inventory_1798098100489,
            contentDescription = "رفوف صيدلية فارغة",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .aspectRatio(4f / 3f)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (hasFilters) "لا توجد أصناف مطابقة للبحث" else "ابدأ بتسجيل أصناف مخزونك",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasFilters) {
                if (isSelectionMode) {
                    "جرّب تغيير عبارة البحث أو المورد — لن تُفقد الأصناف التي حددتها سابقًا."
                } else {
                    "جرّب تغيير كلمة البحث أو بلد المنشأ أو الشكل الصيدلاني أو المورد."
                }
            } else {
                "أضف أول صنف دوائي مع المورد والتركيز والمادة العلمية ومراقبة تاريخ الانتهاء."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        if (hasFilters) {
            Button(onClick = onClearFilters, modifier = Modifier.testTag("clear_filters_btn")) {
                Text("مسح التصفية")
            }
        } else if (!isSelectionMode) {
            Button(onClick = onAddProduct, modifier = Modifier.testTag("empty_add_product_btn")) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("إضافة أول صنف")
            }
        }
    }
}

@Composable
private fun AdvancedFilterDropdownButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isActive) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SearchResultsSummaryStrip(
    totalMatches: Int,
    totalSuppliers: Int,
    groupedBySupplier: Boolean,
    onToggleGrouped: (Boolean) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$totalMatches نتيجة • $totalSuppliers مورد",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = groupedBySupplier,
                    onClick = { onToggleGrouped(true) },
                    label = { Text("حسب المورد", maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("search_view_grouped_chip")
                )
                FilterChip(
                    selected = !groupedBySupplier,
                    onClick = { onToggleGrouped(false) },
                    label = { Text("قائمة", maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("search_view_flat_chip")
                )
            }
        }
    }
}

private fun buildMatchBadgeLabel(match: RankedProductMatch, hasQuery: Boolean): String? {
    if (!hasQuery) return null
    return when {
        match.isFuzzy -> "تطابق تقريبي"
        match.strengthMatch == StrengthMatchKind.EQUIVALENT_UNIT -> "تركيز مكافئ مطابق"
        match.matchedField == SearchMatchField.ACTIVE_INGREDIENT -> "مطابق بالمادة العلمية"
        match.matchedField == SearchMatchField.ALIAS -> "مطابق بمرادف المادة"
        match.matchedField == SearchMatchField.MANUFACTURER -> "مطابق بالشركة المصنعة"
        match.matchedField == SearchMatchField.SUPPLIER -> "مطابق باسم المورد"
        else -> null
    }
}

