package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Factory
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ExpiryAlertSettingsEntity
import com.example.data.local.ExpiryEvaluator
import com.example.data.local.OriginCountries
import com.example.data.local.ProductListItem
import com.example.data.local.SupplierEntity
import com.example.export.MultiProductShareBundle
import com.example.ui.components.ExpiryStatusBadge
import com.example.ui.components.ImageZoomViewerDialog
import com.example.ui.components.MultiProductShareSheet
import com.example.ui.components.ProductShareSheet
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.SupplierEditorDialog
import com.example.ui.viewmodel.NahbalViewModel
import com.example.util.DateUtils
import com.example.util.FormatUtils
import com.example.util.TextNormalizer

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SupplierProductsScreen(
    supplierId: Long,
    viewModel: NahbalViewModel,
    onNavigateBack: () -> Unit,
    onOpenProductDetail: (Long) -> Unit,
    onAddProductForSupplier: (Long) -> Unit,
    onOpenMultiShareReview: () -> Unit
) {
    val context = LocalContext.current
    val supplierFlow = remember(supplierId) { viewModel.observeSupplierById(supplierId) }
    val productsFlow = remember(supplierId) { viewModel.observeProductsForSupplier(supplierId) }
    val supplier by supplierFlow.collectAsStateWithLifecycle(initialValue = null)
    val products by productsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val alertSettings by viewModel.alertSettings.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var isSelectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showEditSupplier by remember { mutableStateOf(false) }
    var zoomedProduct by remember { mutableStateOf<ProductListItem?>(null) }
    var singleShareProduct by remember { mutableStateOf<ProductListItem?>(null) }
    var multiShareBundle by remember { mutableStateOf<MultiProductShareBundle?>(null) }

    val filteredProducts = remember(products, searchQuery) {
        val norm = TextNormalizer.normalize(searchQuery)
        if (norm.isEmpty()) products
        else products.filter { item ->
            val p = item.product
            p.normalizedSearch.contains(norm) ||
                TextNormalizer.normalize(p.nameAr).contains(norm) ||
                TextNormalizer.normalize(p.nameEn).contains(norm) ||
                TextNormalizer.normalize(p.ingredientAr).contains(norm) ||
                TextNormalizer.normalize(p.ingredientEn).contains(norm) ||
                TextNormalizer.normalize(p.dosageFormAr).contains(norm) ||
                TextNormalizer.normalize(p.countryOfOrigin).contains(norm) ||
                TextNormalizer.normalize(p.manufacturer).contains(norm)
        }
    }

    val supplierName = supplier?.name ?: products.firstOrNull()?.supplierName ?: "المورد"

    fun dialPhone(raw: String) {
        val clean = raw.filter { it.isDigit() || it == '+' }
        if (clean.isEmpty()) return
        try {
            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")))
        } catch (_: Exception) {
            viewModel.showFeedback("تعذر فتح تطبيق الاتصال.", isError = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = supplierName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${products.size} صنف مسجل لدى هذا المورد",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("supplier_products_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    if (products.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                viewModel.loadSupplierProductsIntoShareReview(
                                    supplierId = supplierId,
                                    supplierName = supplierName,
                                    productIds = if (isSelectMode && selectedIds.isNotEmpty()) selectedIds else null,
                                    onReady = onOpenMultiShareReview
                                )
                            },
                            modifier = Modifier.testTag("supplier_top_share_btn")
                        ) {
                            Icon(
                                Icons.Outlined.Share,
                                contentDescription = "مشاركة أصناف المورد",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (supplier != null) {
                        IconButton(
                            onClick = { showEditSupplier = true },
                            modifier = Modifier.testTag("supplier_top_edit_btn")
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = "تعديل بيانات المورد")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (!isSelectMode) {
                ExtendedFloatingActionButton(
                    onClick = { onAddProductForSupplier(supplierId) },
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text("صنف جديد للمورد") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("supplier_add_product_fab")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = 8.dp,
                    bottom = if (isSelectMode) 108.dp else 92.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Supplier Info & Quick Actions Card
                item(key = "supplier_header_card") {
                    SupplierInfoHeaderCard(
                        supplier = supplier,
                        fallbackName = supplierName,
                        productCount = products.size,
                        onDial = ::dialPhone,
                        onShareAllReview = {
                            viewModel.loadSupplierProductsIntoShareReview(
                                supplierId = supplierId,
                                supplierName = supplierName,
                                onReady = onOpenMultiShareReview
                            )
                        },
                        onShareAllDirect = {
                            viewModel.prepareSupplierShareBundle(
                                supplierId = supplierId,
                                supplierName = supplierName,
                                onReady = { multiShareBundle = it }
                            )
                        }
                    )
                }

                // 2. Search & Selection Toolbar
                if (products.isNotEmpty()) {
                    item(key = "supplier_search_toolbar") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("ابحث داخل أصناف $supplierName...") },
                                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Outlined.Close, contentDescription = "مسح البحث")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("supplier_products_search_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(
                                    onClick = {
                                        isSelectMode = !isSelectMode
                                        if (!isSelectMode) selectedIds = emptySet()
                                    },
                                    modifier = Modifier.testTag("supplier_toggle_select_mode_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isSelectMode) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isSelectMode) "إنهاء التحديد" else "تحديد أصناف للمشاركة")
                                }

                                if (isSelectMode) {
                                    val visibleIds = filteredProducts.map { it.product.id }.toSet()
                                    val allSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedIds }
                                    TextButton(
                                        onClick = {
                                            selectedIds = if (allSelected) {
                                                selectedIds - visibleIds
                                            } else {
                                                selectedIds + visibleIds
                                            }
                                        },
                                        modifier = Modifier.testTag("supplier_select_all_btn")
                                    ) {
                                        Icon(Icons.Outlined.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (allSelected) "إلغاء الكل" else "تحديد الكل (${visibleIds.size})")
                                    }
                                } else {
                                    Text(
                                        text = "عرض ${filteredProducts.size} من ${products.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Empty State OR Full-Specs Product Cards
                if (products.isEmpty()) {
                    item(key = "supplier_empty_state") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Inventory2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "لا توجد أصناف مسجلة لدى «$supplierName» بعد",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "اضغط الزر أدناه لإضافة أول صنف مرتبط بهذا المورد مباشرة.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(onClick = { onAddProductForSupplier(supplierId) }) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إضافة صنف لهذا المورد")
                            }
                        }
                    }
                } else if (filteredProducts.isEmpty()) {
                    item(key = "supplier_search_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("لا توجد أصناف مطابقة للبحث.", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = { searchQuery = "" }) {
                                Text("إظهار جميع أصناف المورد")
                            }
                        }
                    }
                } else {
                    items(filteredProducts, key = { it.product.id }) { item ->
                        val isSelected = item.product.id in selectedIds
                        SupplierProductSpecCard(
                            item = item,
                            settings = alertSettings,
                            isSelectMode = isSelectMode,
                            isSelected = isSelected,
                            onCardClick = {
                                if (isSelectMode) {
                                    selectedIds = if (isSelected) selectedIds - item.product.id else selectedIds + item.product.id
                                } else {
                                    onOpenProductDetail(item.product.id)
                                }
                            },
                            onImageClick = { zoomedProduct = item },
                            onShareSingle = { singleShareProduct = item }
                        )
                    }
                }
            }

            // Bottom Action Bar when Multi-Select is active
            AnimatedVisibility(
                visible = isSelectMode,
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            enabled = selectedIds.isNotEmpty(),
                            onClick = {
                                viewModel.loadSupplierProductsIntoShareReview(
                                    supplierId = supplierId,
                                    supplierName = supplierName,
                                    productIds = selectedIds,
                                    onReady = {
                                        isSelectMode = false
                                        selectedIds = emptySet()
                                        onOpenMultiShareReview()
                                    }
                                )
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("supplier_review_selected_btn")
                        ) {
                            Text("مراجعة (${selectedIds.size})")
                        }
                        Button(
                            enabled = selectedIds.isNotEmpty(),
                            onClick = {
                                viewModel.prepareSupplierShareBundle(
                                    supplierId = supplierId,
                                    supplierName = supplierName,
                                    productIds = selectedIds,
                                    onReady = { multiShareBundle = it }
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("supplier_share_selected_btn")
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("مشاركة المحدد (${selectedIds.size})")
                        }
                    }
                }
            }
        }
    }

    if (showEditSupplier && supplier != null) {
        val current = supplier!!
        SupplierEditorDialog(
            existing = current,
            onDismiss = { showEditSupplier = false },
            onSave = { name, phone, managerPhone, salesPhone, warehousePhone, email, address, notes ->
                viewModel.saveSupplier(
                    id = current.id,
                    name = name,
                    phone = phone,
                    managerPhone = managerPhone,
                    salesPhone = salesPhone,
                    warehousePhone = warehousePhone,
                    email = email,
                    address = address,
                    notes = notes
                ) {
                    showEditSupplier = false
                }
            }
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

    singleShareProduct?.let { item ->
        ProductShareSheet(
            item = item,
            settings = alertSettings,
            mediaStorage = viewModel.mediaStorage,
            onFeedback = { msg -> viewModel.showFeedback(msg) },
            onDismiss = { singleShareProduct = null }
        )
    }

    multiShareBundle?.let { bundle ->
        MultiProductShareSheet(
            bundle = bundle,
            settings = alertSettings,
            mediaStorage = viewModel.mediaStorage,
            onFeedback = { msg, isErr -> viewModel.showFeedback(msg, isErr) },
            onShareLaunched = {
                multiShareBundle = null
                isSelectMode = false
                selectedIds = emptySet()
                viewModel.showFeedback("تم تجهيز مشاركة ${bundle.totalProducts} صنف من «$supplierName».")
            },
            onDismiss = { multiShareBundle = null }
        )
    }
}

@Composable
private fun SupplierInfoHeaderCard(
    supplier: SupplierEntity?,
    fallbackName: String,
    productCount: Int,
    onDial: (String) -> Unit,
    onShareAllReview: () -> Unit,
    onShareAllDirect: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Business,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = supplier?.name ?: fallbackName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "إجمالي الأصناف المتوفرة: $productCount صنف",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (supplier != null && (
                    supplier.phone.isNotBlank() ||
                        supplier.managerPhone.isNotBlank() ||
                        supplier.salesPhone.isNotBlank() ||
                        supplier.warehousePhone.isNotBlank() ||
                        supplier.email.isNotBlank() ||
                        supplier.address.isNotBlank() ||
                        supplier.notes.isNotBlank()
                    )
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (supplier.phone.isNotBlank()) {
                        DialableInfoLine("الهاتف الرئيسي", supplier.phone, onDial)
                    }
                    if (supplier.managerPhone.isNotBlank()) {
                        DialableInfoLine("هاتف المدير", supplier.managerPhone, onDial)
                    }
                    if (supplier.salesPhone.isNotBlank()) {
                        DialableInfoLine("رقم المبيعات", supplier.salesPhone, onDial)
                    }
                    if (supplier.warehousePhone.isNotBlank()) {
                        DialableInfoLine("رقم أمين المخازن", supplier.warehousePhone, onDial)
                    }
                    if (supplier.email.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Email, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                            Text(FormatUtils.ltr(supplier.email), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (supplier.address.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                            Text(supplier.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (supplier.notes.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Notes, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                            Text(supplier.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (productCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onShareAllDirect,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("supplier_share_all_direct_btn")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("مشاركة الكل ($productCount)", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onShareAllReview,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("supplier_review_all_btn")
                    ) {
                        Text("تنظيم ومراجعة", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun DialableInfoLine(label: String, phone: String, onDial: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onDial(phone) }
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(Icons.Outlined.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
        Text(
            text = "$label: ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = FormatUtils.ltr(phone),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupplierProductSpecCard(
    item: ProductListItem,
    settings: ExpiryAlertSettingsEntity,
    isSelectMode: Boolean,
    isSelected: Boolean,
    onCardClick: () -> Unit,
    onImageClick: () -> Unit,
    onShareSingle: () -> Unit
) {
    val p = item.product
    val strengthText = FormatUtils.formatStrength(p.strengthValue, p.strengthUnit)
    val eval = remember(p.expiryDateEpochDay, settings) {
        ExpiryEvaluator.evaluate(p.expiryDateEpochDay, settings)
    }
    val originFlag = remember(p.countryOfOrigin) {
        OriginCountries.flagFor(p.countryOfOrigin)
    }
    val ingredientText = buildString {
        if (p.ingredientAr.isNotBlank()) append(p.ingredientAr)
        if (p.ingredientAr.isNotBlank() && p.ingredientEn.isNotBlank()) append(" / ")
        if (p.ingredientEn.isNotBlank()) append(FormatUtils.ltr(p.ingredientEn))
    }

    Card(
        onClick = onCardClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("supplier_product_card_${p.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Row: Checkbox (optional) + Thumbnail + AR/EN names + Single Share button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isSelectMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onCardClick() },
                        modifier = Modifier.testTag("supplier_product_checkbox_${p.id}")
                    )
                }

                ProductThumbnail(
                    imagePath = p.imagePath,
                    thumbnailPath = p.thumbnailPath,
                    sizeDp = 76,
                    onImageClick = onImageClick
                )

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = p.nameAr.ifBlank { FormatUtils.ltr(p.nameEn) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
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
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (strengthText.isNotBlank()) {
                            SpecBadge(
                                text = strengthText,
                                container = MaterialTheme.colorScheme.primaryContainer,
                                content = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        if (p.dosageFormAr.isNotBlank()) {
                            SpecBadge(
                                text = p.dosageFormAr,
                                container = MaterialTheme.colorScheme.secondaryContainer,
                                content = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        if (!p.audioPath.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(Icons.Outlined.AudioFile, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                                    Text("صوت", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                }
                            }
                        }
                    }
                }

                if (!isSelectMode) {
                    IconButton(
                        onClick = onShareSingle,
                        modifier = Modifier.testTag("supplier_product_share_${p.id}")
                    ) {
                        Icon(
                            Icons.Outlined.Share,
                            contentDescription = "مشاركة هذا الصنف",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

            // Full Specifications Block
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (ingredientText.isNotBlank()) {
                    SpecRow(Icons.Outlined.Science, "المادة العلمية", ingredientText)
                }
                if (p.manufacturer.isNotBlank()) {
                    SpecRow(Icons.Outlined.Factory, "الشركة المصنعة", p.manufacturer)
                }
                if (p.countryOfOrigin.isNotBlank()) {
                    val label = if (originFlag.isNotBlank()) "$originFlag ${p.countryOfOrigin}" else p.countryOfOrigin
                    SpecRow(Icons.Outlined.Public, "بلد المنشأ", label)
                }
                p.quotationDateEpochDay?.let { qDay ->
                    SpecRow(Icons.Outlined.CalendarMonth, "تاريخ عرض السعر", FormatUtils.ltr(DateUtils.formatFullDate(qDay)))
                }
                if (p.notes.isNotBlank()) {
                    SpecRow(Icons.Outlined.Notes, "ملاحظات", p.notes)
                }
            }

            // Highlighted Quantity + Price Strip
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Outlined.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "الكمية: ${FormatUtils.formatQuantity(p.quantity)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = FormatUtils.formatPrice(p.price, p.currencyCode),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Expiry Date + Full Arabic Breakdown Status Badge
            if (p.expiryDateEpochDay != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "الانتهاء: ${FormatUtils.ltr(DateUtils.formatFullDate(p.expiryDateEpochDay))}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    ExpiryStatusBadge(evaluation = eval, compact = false)
                }
            }
        }
    }
}

@Composable
private fun SpecBadge(
    text: String,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color
) {
    Surface(shape = RoundedCornerShape(6.dp), color = container) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = content,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun SpecRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(15.dp)
        )
        Text(
            text = "$label: ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
