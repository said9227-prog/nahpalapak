package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ActiveIngredientEntity
import com.example.data.local.AlertLevel
import com.example.data.local.CurrencyEntity
import com.example.data.local.DosageFormEntity
import com.example.data.local.ExpiryAlertSettingsEntity
import com.example.data.local.ExpiryBucket
import com.example.data.local.ExpiryEvaluator
import com.example.data.local.IngredientSuggestion
import com.example.data.local.MeasurementUnitEntity
import com.example.data.local.NotificationHistoryEntity
import com.example.data.local.AppPreferences
import com.example.data.local.ProductFormDraft
import com.example.data.local.ProductListItem
import com.example.data.local.ShareListWithMeta
import com.example.data.local.ShareTemplateEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierWithCount
import com.example.data.repository.NahbalRepository
import com.example.data.repository.RepoResult
import com.example.export.ExpiryWindowFilter
import com.example.export.MultiProductShareBundle
import com.example.export.MultiProductShareGrouping
import com.example.export.ShareExportConfig
import com.example.export.ShareLayoutMode
import com.example.export.ShareSortOption
import com.example.export.SmartSelectionFilter
import com.example.search.AdvancedSearchFilter
import com.example.search.DosageFormFilterOption
import com.example.search.OriginFilterOption
import com.example.search.PharmaceuticalSearchResult
import com.example.search.StrengthParser
import com.example.media.AudioPlayerController
import com.example.media.AudioPlayerState
import com.example.media.MediaOpResult
import com.example.media.MediaStorageManager
import com.example.media.VoiceRecorderHelper
import com.example.util.DateUtils
import com.example.util.TextNormalizer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class UiFeedback(val messageAr: String, val isError: Boolean = false)

data class ExpirySummaryCounts(
    val totalWithExpiry: Int = 0,
    val approachingCount: Int = 0,
    val urgentCount: Int = 0,
    val expiredCount: Int = 0,
    val validCount: Int = 0
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class NahbalViewModel(
    private val repository: NahbalRepository,
    private val voiceRecorder: VoiceRecorderHelper,
    private val preferences: AppPreferences
) : ViewModel() {

    val mediaStorage: MediaStorageManager get() = repository.mediaStorage
    val isDarkMode: StateFlow<Boolean> = preferences.isDarkMode
    val fontScale: StateFlow<Float> = preferences.fontScale

    fun toggleDarkMode() {
        preferences.toggleDarkMode()
    }

    fun setDarkMode(enabled: Boolean) {
        preferences.setDarkMode(enabled)
    }

    fun setFontScale(scale: Float) {
        preferences.setFontScale(scale)
    }

    fun resetFontScale() {
        preferences.resetFontScale()
    }

    fun showFeedback(messageAr: String, isError: Boolean = false) {
        emitFeedback(messageAr, isError)
    }

    val audioPlayer = AudioPlayerController(viewModelScope)
    val audioPlayerState: StateFlow<AudioPlayerState> = audioPlayer.state

    private val _feedback = MutableSharedFlow<UiFeedback>(extraBufferCapacity = 8)
    val feedback: SharedFlow<UiFeedback> = _feedback.asSharedFlow()

    // Reference lists
    val units: StateFlow<List<MeasurementUnitEntity>> = repository.observeUnits()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dosageForms: StateFlow<List<DosageFormEntity>> = repository.observeDosageForms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currencies: StateFlow<List<CurrencyEntity>> = repository.observeCurrencies()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val suppliersWithCount: StateFlow<List<SupplierWithCount>> = repository.observeSuppliersWithCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSuppliers: StateFlow<List<SupplierEntity>> = repository.observeAllSuppliers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val alertSettings: StateFlow<ExpiryAlertSettingsEntity> = repository.observeSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ExpiryAlertSettingsEntity())

    val unreadNotificationCount: StateFlow<Int> = repository.observeUnreadNotificationCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _ingredientCount = MutableStateFlow(0)
    val ingredientCount: StateFlow<Int> = _ingredientCount.asStateFlow()

    // Advanced Inventory Search & Filters (simultaneous: Query + Origin + Dosage Form + Supplier)
    private val _inventorySupplierFilter = MutableStateFlow<Long?>(null)
    val inventorySupplierFilter: StateFlow<Long?> = _inventorySupplierFilter.asStateFlow()

    private val _inventoryOriginFilter = MutableStateFlow<OriginFilterOption?>(null)
    val inventoryOriginFilter: StateFlow<OriginFilterOption?> = _inventoryOriginFilter.asStateFlow()

    private val _inventoryDosageFormFilter = MutableStateFlow<DosageFormFilterOption?>(null)
    val inventoryDosageFormFilter: StateFlow<DosageFormFilterOption?> = _inventoryDosageFormFilter.asStateFlow()

    private val _inventorySearchQuery = MutableStateFlow("")
    val inventorySearchQuery: StateFlow<String> = _inventorySearchQuery.asStateFlow()

    private val _groupSearchBySupplier = MutableStateFlow(true)
    val groupSearchBySupplier: StateFlow<Boolean> = _groupSearchBySupplier.asStateFlow()

    private val _searchVisibleLimit = MutableStateFlow(60)
    val searchVisibleLimit: StateFlow<Int> = _searchVisibleLimit.asStateFlow()

    val availableOriginFilters: StateFlow<List<OriginFilterOption>> = repository.observeAvailableOriginFilters()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val availableDosageFormFilters: StateFlow<List<DosageFormFilterOption>> = repository.observeAvailableDosageFormFilters()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val advancedSearchFilter: StateFlow<AdvancedSearchFilter> = combine(
        _inventorySearchQuery,
        _inventorySupplierFilter,
        _inventoryOriginFilter,
        _inventoryDosageFormFilter
    ) { query, supplierId, origin, dosageForm ->
        AdvancedSearchFilter(
            query = query,
            supplierId = supplierId,
            originCountry = origin,
            dosageForm = dosageForm
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AdvancedSearchFilter())

    val smartSearchResult: StateFlow<PharmaceuticalSearchResult> = combine(
        _inventorySearchQuery.debounce(180),
        _inventorySupplierFilter,
        _inventoryOriginFilter,
        _inventoryDosageFormFilter
    ) { query, supplierId, origin, dosageForm ->
        AdvancedSearchFilter(
            query = query,
            supplierId = supplierId,
            originCountry = origin,
            dosageForm = dosageForm
        )
    }.flatMapLatest { filter ->
        repository.observeSmartSearchResults(filter)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        PharmaceuticalSearchResult(parsedQuery = StrengthParser.parseFromQuery(""))
    )

    val inventoryProducts: StateFlow<List<ProductListItem>> = smartSearchResult
        .mapLatest { result -> result.rankedItems.map { it.item } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // All products for expiry monitor and selection resolution
    private val _allProducts = repository.observeProducts(null, "")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Multi-product selection & sharing state (independent from regular inventory view)
    private val _isSelectionMode = MutableStateFlow(false)
    val isSelectionMode: StateFlow<Boolean> = _isSelectionMode.asStateFlow()

    private val _selectedProductIds = MutableStateFlow<Set<Long>>(linkedSetOf())
    val selectedProductIds: StateFlow<Set<Long>> = _selectedProductIds.asStateFlow()

    private val _selectionSupplierFilter = MutableStateFlow<Long?>(null)
    val selectionSupplierFilter: StateFlow<Long?> = _selectionSupplierFilter.asStateFlow()

    private val _selectionSearchQuery = MutableStateFlow("")
    val selectionSearchQuery: StateFlow<String> = _selectionSearchQuery.asStateFlow()

    private val _smartFilter = MutableStateFlow(SmartSelectionFilter())
    val smartFilter: StateFlow<SmartSelectionFilter> = _smartFilter.asStateFlow()

    private val _shareConfig = MutableStateFlow(ShareExportConfig())
    val shareConfig: StateFlow<ShareExportConfig> = _shareConfig.asStateFlow()

    private val _activeSavedListId = MutableStateFlow(0L)
    val activeSavedListId: StateFlow<Long> = _activeSavedListId.asStateFlow()

    private val _activeSavedListName = MutableStateFlow("")
    val activeSavedListName: StateFlow<String> = _activeSavedListName.asStateFlow()

    private val _reviewSearchQuery = MutableStateFlow("")
    val reviewSearchQuery: StateFlow<String> = _reviewSearchQuery.asStateFlow()

    // Saved Share Lists & Reusable Templates
    val savedShareLists: StateFlow<List<ShareListWithMeta>> = repository.observeShareListsWithMeta()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shareTemplates: StateFlow<List<ShareTemplateEntity>> = repository.observeShareTemplates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Instant reactive product results inside Selection Mode (supports multi-term search + supplier + dosage form + expiry + price range)
    val selectionFilteredProducts: StateFlow<List<ProductListItem>> = combine(
        _allProducts,
        _smartFilter
    ) { allItems, filter ->
        SmartSelectionFilter.apply(allItems, filter)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Distinct dosage forms available across inventory for quick category selection
    val availableDosageFormsInInventory: StateFlow<List<String>> = _allProducts.mapLatest { list ->
        list.map { it.product.dosageFormAr.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Selected items always resolved dynamically from live DB rows (never stale UI snapshots)
    val selectedProducts: StateFlow<List<ProductListItem>> = combine(
        _allProducts,
        _selectedProductIds
    ) { allItems, ids ->
        if (ids.isEmpty()) emptyList()
        else allItems.filter { it.product.id in ids }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedShareBundle: StateFlow<MultiProductShareBundle> = combine(
        selectedProducts,
        _shareConfig
    ) { items, cfg ->
        MultiProductShareGrouping.groupBySupplier(items, cfg)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MultiProductShareBundle())

    val filteredReviewBundle: StateFlow<MultiProductShareBundle> = combine(
        selectedProducts,
        _reviewSearchQuery,
        _shareConfig
    ) { items, rawQuery, cfg ->
        val q = TextNormalizer.normalize(rawQuery)
        val filtered = if (q.isEmpty()) {
            items
        } else {
            val terms = SmartSelectionFilter.parseTerms(rawQuery)
            items.filter { item ->
                val p = item.product
                val hay = "${p.normalizedSearch} | ${TextNormalizer.normalize(item.supplierName)} | ${TextNormalizer.normalize(p.nameAr)} | ${TextNormalizer.normalize(p.nameEn)} | ${TextNormalizer.normalize(p.ingredientAr)} | ${TextNormalizer.normalize(p.ingredientEn)} | ${TextNormalizer.normalize(p.dosageFormAr)}"
                terms.any { hay.contains(it) }
            }
        }
        MultiProductShareGrouping.groupBySupplier(filtered, cfg)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MultiProductShareBundle())

    val expirySummary: StateFlow<ExpirySummaryCounts> = combine(_allProducts, alertSettings) { items, settings ->
        var approaching = 0
        var urgent = 0
        var expired = 0
        var valid = 0
        var total = 0
        items.forEach { item ->
            val eval = ExpiryEvaluator.evaluate(item.product.expiryDateEpochDay, settings)
            if (item.product.expiryDateEpochDay != null) total++
            when (eval.bucket) {
                ExpiryBucket.APPROACHING -> approaching++
                ExpiryBucket.URGENT -> urgent++
                ExpiryBucket.EXPIRED -> expired++
                ExpiryBucket.VALID -> valid++
                else -> {}
            }
        }
        ExpirySummaryCounts(total, approaching, urgent, expired, valid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ExpirySummaryCounts())

    // Expiry monitor screen filters
    private val _expiryBucketFilter = MutableStateFlow(ExpiryBucket.APPROACHING)
    val expiryBucketFilter: StateFlow<ExpiryBucket> = _expiryBucketFilter.asStateFlow()

    private val _expirySupplierFilter = MutableStateFlow<Long?>(null)
    val expirySupplierFilter: StateFlow<Long?> = _expirySupplierFilter.asStateFlow()

    val filteredExpiryProducts: StateFlow<List<Pair<ProductListItem, com.example.data.local.ExpiryEvaluation>>> =
        combine(_allProducts, alertSettings, _expiryBucketFilter, _expirySupplierFilter) { items, settings, bucket, supplierId ->
            items.asSequence()
                .filter { supplierId == null || it.product.supplierId == supplierId }
                .map { it to ExpiryEvaluator.evaluate(it.product.expiryDateEpochDay, settings) }
                .filter { (_, eval) ->
                    when (bucket) {
                        ExpiryBucket.ALL -> eval.bucket != ExpiryBucket.NO_EXPIRY
                        else -> eval.bucket == bucket
                    }
                }
                .sortedBy { it.second.daysRemaining ?: Long.MAX_VALUE }
                .toList()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Notification Center filters
    private val _notifUnreadOnly = MutableStateFlow(false)
    val notifUnreadOnly: StateFlow<Boolean> = _notifUnreadOnly.asStateFlow()

    private val _notifSupplierFilter = MutableStateFlow<Long?>(null)
    val notifSupplierFilter: StateFlow<Long?> = _notifSupplierFilter.asStateFlow()

    private val _notifLevelFilter = MutableStateFlow<AlertLevel?>(null)
    val notifLevelFilter: StateFlow<AlertLevel?> = _notifLevelFilter.asStateFlow()

    val notificationHistory: StateFlow<List<NotificationHistoryEntity>> = combine(
        _notifUnreadOnly,
        _notifSupplierFilter,
        _notifLevelFilter
    ) { unread, supplierId, level -> Triple(unread, supplierId, level) }
        .flatMapLatest { (unread, supplierId, level) ->
            repository.observeNotificationHistory(unread, supplierId, level?.name)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Product Form state
    private val _formDraft = MutableStateFlow(ProductFormDraft())
    val formDraft: StateFlow<ProductFormDraft> = _formDraft.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _isProcessingMedia = MutableStateFlow(false)
    val isProcessingMedia: StateFlow<Boolean> = _isProcessingMedia.asStateFlow()

    private val _isRecordingAudio = MutableStateFlow(false)
    val isRecordingAudio: StateFlow<Boolean> = _isRecordingAudio.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0)
    val recordingSeconds: StateFlow<Int> = _recordingSeconds.asStateFlow()

    // Active ingredient real-time autocomplete
    private val _ingredientSearchQuery = MutableStateFlow("")
    val ingredientSuggestions: StateFlow<List<IngredientSuggestion>> = _ingredientSearchQuery
        .debounce(120)
        .mapLatest { q ->
            if (q.trim().isEmpty()) emptyList() else repository.searchIngredients(q, limit = 20)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            _ingredientCount.value = repository.countActiveIngredients()
            repository.ensureBuiltInShareTemplates()
        }
    }

    fun refreshIngredientCount() {
        viewModelScope.launch {
            _ingredientCount.value = repository.countActiveIngredients()
        }
    }

    // Inventory filter actions (all 3+ criteria work simultaneously & independently)
    fun setInventorySupplierFilter(supplierId: Long?) {
        _inventorySupplierFilter.value = supplierId
        _searchVisibleLimit.value = 60
    }

    fun setInventoryOriginFilter(origin: OriginFilterOption?) {
        _inventoryOriginFilter.value = origin
        _searchVisibleLimit.value = 60
    }

    fun setInventoryDosageFormFilter(dosageForm: DosageFormFilterOption?) {
        _inventoryDosageFormFilter.value = dosageForm
        _searchVisibleLimit.value = 60
    }

    fun setInventorySearchQuery(query: String) {
        _inventorySearchQuery.value = query
        _searchVisibleLimit.value = 60
    }

    fun setGroupSearchBySupplier(enabled: Boolean) {
        _groupSearchBySupplier.value = enabled
    }

    fun loadMoreSearchResults() {
        _searchVisibleLimit.update { it + 60 }
    }

    fun clearAllInventoryFilters() {
        _inventorySearchQuery.value = ""
        _inventorySupplierFilter.value = null
        _inventoryOriginFilter.value = null
        _inventoryDosageFormFilter.value = null
        _searchVisibleLimit.value = 60
    }

    // Multi-product selection actions (strictly by real DB product.id, no duplicates)
    fun enterSelectionMode(initialProductId: Long? = null, keepExistingSavedList: Boolean = false) {
        val initSup = _inventorySupplierFilter.value
        val initQuery = _inventorySearchQuery.value
        _selectionSupplierFilter.value = initSup
        _selectionSearchQuery.value = initQuery
        _smartFilter.value = SmartSelectionFilter(searchQuery = initQuery, supplierId = initSup)
        _reviewSearchQuery.value = ""
        if (!keepExistingSavedList) {
            _activeSavedListId.value = 0L
            _activeSavedListName.value = ""
        }
        _isSelectionMode.value = true
        if (initialProductId != null && initialProductId > 0L) {
            _selectedProductIds.update { current ->
                LinkedHashSet(current).apply { add(initialProductId) }
            }
        }
    }

    fun exitSelectionMode(clearSelections: Boolean = true) {
        _isSelectionMode.value = false
        _selectionSearchQuery.value = ""
        _selectionSupplierFilter.value = null
        _smartFilter.value = SmartSelectionFilter()
        _reviewSearchQuery.value = ""
        if (clearSelections) {
            _selectedProductIds.value = linkedSetOf()
            _activeSavedListId.value = 0L
            _activeSavedListName.value = ""
            _shareConfig.value = ShareExportConfig()
        }
    }

    fun setSelectionSupplierFilter(supplierId: Long?) {
        // Switching supplier filter NEVER clears existing selections
        _selectionSupplierFilter.value = supplierId
        _smartFilter.update { it.copy(supplierId = supplierId) }
    }

    fun setSelectionSearchQuery(query: String) {
        // Typing single or multi-term search query NEVER clears existing selections
        _selectionSearchQuery.value = query
        _smartFilter.update { it.copy(searchQuery = query) }
    }

    fun updateSmartFilter(transform: (SmartSelectionFilter) -> SmartSelectionFilter) {
        _smartFilter.update(transform)
        val latest = _smartFilter.value
        _selectionSupplierFilter.value = latest.supplierId
        _selectionSearchQuery.value = latest.searchQuery
    }

    fun resetSmartFilters() {
        _smartFilter.value = SmartSelectionFilter()
        _selectionSupplierFilter.value = null
        _selectionSearchQuery.value = ""
    }

    fun setReviewSearchQuery(query: String) {
        _reviewSearchQuery.value = query
    }

    fun toggleProductSelection(productId: Long) {
        if (productId <= 0L) return
        _selectedProductIds.update { current ->
            val next = LinkedHashSet(current)
            if (!next.add(productId)) {
                next.remove(productId)
            }
            next
        }
    }

    fun selectAllCurrentSelectionResults() {
        val visibleIds = selectionFilteredProducts.value.map { it.product.id }
        if (visibleIds.isEmpty()) return
        _selectedProductIds.update { current ->
            LinkedHashSet(current).apply { addAll(visibleIds) }
        }
        emitFeedback("تمت إضافة ${visibleIds.size} صنف من النتائج الظاهرة.")
    }

    fun selectAllBySupplier(supplierId: Long) {
        val matching = _allProducts.value.filter { it.product.supplierId == supplierId }
        val ids = matching.map { it.product.id }
        if (ids.isEmpty()) {
            emitFeedback("لا توجد أصناف مسجلة لهذا المورد.", isError = true)
            return
        }
        _selectedProductIds.update { current ->
            LinkedHashSet(current).apply { addAll(ids) }
        }
        emitFeedback("تم تحديد ${ids.size} صنف من المورد ${matching.first().supplierName}.")
    }

    fun selectAllByDosageForm(dosageFormAr: String) {
        val norm = TextNormalizer.normalize(dosageFormAr)
        val ids = _allProducts.value
            .filter { TextNormalizer.normalize(it.product.dosageFormAr) == norm }
            .map { it.product.id }
        if (ids.isEmpty()) {
            emitFeedback("لا توجد أصناف بهذا الشكل العلاجي.", isError = true)
            return
        }
        _selectedProductIds.update { current ->
            LinkedHashSet(current).apply { addAll(ids) }
        }
        emitFeedback("تم تحديد ${ids.size} صنف من تصنيف ($dosageFormAr).")
    }

    fun selectAllByExpiryWindow(window: ExpiryWindowFilter) {
        val filtered = SmartSelectionFilter.apply(
            _allProducts.value,
            SmartSelectionFilter(expiryWindow = window)
        )
        val ids = filtered.map { it.product.id }
        if (ids.isEmpty()) {
            emitFeedback("لا توجد أصناف ضمن فترة الصلاحية المحددة.", isError = true)
            return
        }
        _selectedProductIds.update { current ->
            LinkedHashSet(current).apply { addAll(ids) }
        }
        emitFeedback("تم تحديد ${ids.size} صنف (${window.labelAr}).")
    }

    fun selectAllByPriceRange(minPriceText: String, maxPriceText: String, currencyCode: String?) {
        val filtered = SmartSelectionFilter.apply(
            _allProducts.value,
            SmartSelectionFilter(minPriceText = minPriceText, maxPriceText = maxPriceText, priceCurrencyCode = currencyCode)
        )
        val ids = filtered.map { it.product.id }
        if (ids.isEmpty()) {
            emitFeedback("لا توجد أصناف ضمن النطاق السعري المحدد.", isError = true)
            return
        }
        _selectedProductIds.update { current ->
            LinkedHashSet(current).apply { addAll(ids) }
        }
        emitFeedback("تم تحديد ${ids.size} صنف ضمن النطاق السعري.")
    }

    fun selectAllProductsInInventory() {
        val allIds = _allProducts.value.map { it.product.id }
        if (allIds.isEmpty()) return
        _selectedProductIds.update { current ->
            LinkedHashSet(current).apply { addAll(allIds) }
        }
    }

    fun removeProductFromSelection(productId: Long) {
        _selectedProductIds.update { current ->
            LinkedHashSet(current).apply { remove(productId) }
        }
    }

    fun clearAllSelections() {
        _selectedProductIds.value = linkedSetOf()
    }

    // === Share Config, Sorting, Reordering & Templates ===
    fun updateShareConfig(transform: (ShareExportConfig) -> ShareExportConfig) {
        _shareConfig.update(transform)
    }

    fun moveSupplierOrder(supplierId: Long, moveUp: Boolean) {
        val currentOrder = selectedShareBundle.value.groups.map { it.supplierId }.toMutableList()
        val idx = currentOrder.indexOf(supplierId)
        if (idx == -1) return
        val target = if (moveUp) idx - 1 else idx + 1
        if (target !in currentOrder.indices) return
        currentOrder[idx] = currentOrder[target].also { currentOrder[target] = currentOrder[idx] }
        _shareConfig.update { it.copy(customSupplierOrder = currentOrder) }
    }

    fun moveItemOrder(productId: Long, groupItems: List<ProductListItem>, moveUp: Boolean) {
        val currentFlatOrder = selectedShareBundle.value.allItems.map { it.product.id }.toMutableList()
        val groupIds = groupItems.map { it.product.id }.toMutableList()
        val gIdx = groupIds.indexOf(productId)
        if (gIdx == -1) return
        val gTarget = if (moveUp) gIdx - 1 else gIdx + 1
        if (gTarget !in groupIds.indices) return
        val otherId = groupIds[gTarget]

        val idxA = currentFlatOrder.indexOf(productId)
        val idxB = currentFlatOrder.indexOf(otherId)
        if (idxA != -1 && idxB != -1) {
            currentFlatOrder[idxA] = otherId
            currentFlatOrder[idxB] = productId
        }
        _shareConfig.update {
            it.copy(
                sortOption = ShareSortOption.CUSTOM,
                customItemOrder = currentFlatOrder
            )
        }
    }

    fun applyShareTemplate(template: ShareTemplateEntity) {
        _shareConfig.update { current ->
            ShareExportConfig.fromTemplate(template).copy(
                customSupplierOrder = current.customSupplierOrder,
                customItemOrder = current.customItemOrder
            )
        }
        emitFeedback("تم تطبيق قالب «${template.name}».")
    }

    fun saveCurrentConfigAsTemplate(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            emitFeedback("يرجى إدخال اسم للقالب.", isError = true)
            return
        }
        viewModelScope.launch {
            val entity = _shareConfig.value.toTemplateEntity(trimmed, isBuiltIn = false)
            when (val res = repository.saveCustomTemplate(entity)) {
                is RepoResult.Success -> emitFeedback("تم حفظ قالب «$trimmed» بنجاح.")
                is RepoResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
        }
    }

    fun deleteCustomTemplate(templateId: Long) {
        viewModelScope.launch {
            repository.deleteCustomTemplate(templateId)
            emitFeedback("تم حذف القالب.")
        }
    }

    // === Saved Share Lists CRUD ===
    fun saveCurrentAsShareList(listName: String, saveAsNew: Boolean = false, onSaved: ((Long) -> Unit)? = null) {
        val trimmed = listName.trim()
        if (trimmed.isEmpty()) {
            emitFeedback("يرجى إدخال اسم لقائمة المشاركة.", isError = true)
            return
        }
        val orderedIds = selectedShareBundle.value.allItems.map { it.product.id }
            .ifEmpty { _selectedProductIds.value.toList() }
        if (orderedIds.isEmpty()) {
            emitFeedback("أضف صنفًا واحدًا على الأقل قبل حفظ القائمة.", isError = true)
            return
        }
        val targetId = if (saveAsNew) 0L else _activeSavedListId.value
        val cfg = _shareConfig.value.let {
            if (it.reportTitle.isBlank()) it.copy(reportTitle = trimmed) else it
        }
        viewModelScope.launch {
            val entity = cfg.toShareListEntity(id = targetId, name = trimmed)
            when (val res = repository.saveShareList(entity, orderedIds)) {
                is RepoResult.Success -> {
                    _activeSavedListId.value = res.data
                    _activeSavedListName.value = trimmed
                    _shareConfig.value = cfg
                    emitFeedback(if (targetId == 0L) "تم حفظ قائمة «$trimmed» بنجاح." else "تم تحديث قائمة «$trimmed».")
                    onSaved?.invoke(res.data)
                }
                is RepoResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
        }
    }

    fun loadSavedShareListForReview(listId: Long, onLoaded: () -> Unit) {
        viewModelScope.launch {
            val loaded = repository.loadShareListWithIds(listId)
            if (loaded == null) {
                emitFeedback("القائمة غير موجودة.", isError = true)
                return@launch
            }
            val (entity, orderedIds) = loaded
            _activeSavedListId.value = entity.id
            _activeSavedListName.value = entity.name
            _selectedProductIds.value = LinkedHashSet(orderedIds)
            _shareConfig.value = ShareExportConfig.fromShareList(entity, orderedIds)
            _reviewSearchQuery.value = ""
            onLoaded()
        }
    }

    fun prepareSavedShareListBundle(listId: Long, onReady: (MultiProductShareBundle) -> Unit) {
        viewModelScope.launch {
            val loaded = repository.loadShareListWithIds(listId)
            if (loaded == null) {
                emitFeedback("القائمة غير موجودة.", isError = true)
                return@launch
            }
            val (entity, orderedIds) = loaded
            if (orderedIds.isEmpty()) {
                emitFeedback("هذه القائمة لا تحتوي على أصناف حاليًا.", isError = true)
                return@launch
            }
            val freshItems = repository.getProductsByIds(orderedIds)
            val cfg = ShareExportConfig.fromShareList(entity, orderedIds)
            val bundle = MultiProductShareGrouping.groupBySupplier(freshItems, cfg)
            if (bundle.isEmpty) {
                emitFeedback("الأصناف المرتبطة بهذه القائمة لم تعد موجودة في المخزون.", isError = true)
            } else {
                onReady(bundle)
            }
        }
    }

    fun duplicateSavedShareList(listId: Long) {
        viewModelScope.launch {
            when (val res = repository.duplicateShareList(listId)) {
                is RepoResult.Success -> emitFeedback("تم إنشاء نسخة من القائمة بنجاح.")
                is RepoResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
        }
    }

    fun renameSavedShareList(listId: Long, newName: String) {
        viewModelScope.launch {
            when (val res = repository.renameShareList(listId, newName)) {
                is RepoResult.Success -> {
                    if (_activeSavedListId.value == listId) {
                        _activeSavedListName.value = newName.trim()
                    }
                    emitFeedback("تمت إعادة تسمية القائمة.")
                }
                is RepoResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
        }
    }

    fun deleteSavedShareList(listId: Long) {
        viewModelScope.launch {
            when (val res = repository.deleteShareList(listId)) {
                is RepoResult.Success -> {
                    if (_activeSavedListId.value == listId) {
                        _activeSavedListId.value = 0L
                        _activeSavedListName.value = ""
                    }
                    emitFeedback("تم حذف قائمة المشاركة دون المساس بالأصناف.")
                }
                is RepoResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
        }
    }

    /**
     * Fetches fresh product + supplier rows directly from Room using real product IDs
     * right before creating text/PDF/Excel shares so stale UI state is never exported.
     */
    fun prepareFreshShareBundle(onReady: (MultiProductShareBundle) -> Unit) {
        val ids = _selectedProductIds.value.toList()
        if (ids.isEmpty()) {
            emitFeedback("يرجى تحديد صنف واحد على الأقل للمشاركة.", isError = true)
            return
        }
        viewModelScope.launch {
            val freshItems = repository.getProductsByIds(ids)
            val freshIds = freshItems.mapTo(linkedSetOf()) { it.product.id }
            if (freshIds.size != _selectedProductIds.value.size) {
                _selectedProductIds.value = freshIds
            }
            val bundle = MultiProductShareGrouping.groupBySupplier(freshItems, _shareConfig.value)
            if (bundle.isEmpty) {
                emitFeedback("لم يتم العثور على الأصناف المحددة في قاعدة البيانات.", isError = true)
            } else {
                onReady(bundle)
            }
        }
    }

    // Expiry filter actions
    fun setExpiryBucketFilter(bucket: ExpiryBucket) {
        _expiryBucketFilter.value = bucket
    }

    fun setExpirySupplierFilter(supplierId: Long?) {
        _expirySupplierFilter.value = supplierId
    }

    // Notification filter actions
    fun setNotifUnreadOnly(unreadOnly: Boolean) {
        _notifUnreadOnly.value = unreadOnly
    }

    fun setNotifSupplierFilter(supplierId: Long?) {
        _notifSupplierFilter.value = supplierId
    }

    fun setNotifLevelFilter(level: AlertLevel?) {
        _notifLevelFilter.value = level
    }

    // Product detail observation
    fun observeProductDetail(productId: Long) = repository.observeProductById(productId)
    fun observeProductIngredients(productId: Long) = repository.observeProductIngredients(productId)

    // Form initialization
    fun startNewProduct(preselectedSupplierId: Long? = null) {
        stopRecordingIfActive()
        _ingredientSearchQuery.value = ""
        _formDraft.value = ProductFormDraft(
            supplierId = preselectedSupplierId ?: _inventorySupplierFilter.value,
            currencyCode = "YER",
            strengthUnit = "mg",
            quotationDateEpochDay = DateUtils.todayEpochDay()
        )
    }

    fun loadProductForEdit(productId: Long) {
        stopRecordingIfActive()
        _ingredientSearchQuery.value = ""
        viewModelScope.launch {
            val loaded = repository.loadDraftForEdit(productId)
            if (loaded != null) {
                _formDraft.value = loaded
            } else {
                emitFeedback("تعذر العثور على بيانات الصنف.", isError = true)
            }
        }
    }

    fun updateDraft(transform: (ProductFormDraft) -> ProductFormDraft) {
        _formDraft.update(transform)
    }

    fun onIngredientSearchChanged(query: String) {
        _ingredientSearchQuery.value = query
    }

    fun clearIngredientSuggestions() {
        _ingredientSearchQuery.value = ""
    }

    fun selectIngredientSuggestion(suggestion: IngredientSuggestion) {
        _formDraft.update {
            it.copy(
                ingredientAr = suggestion.nameAr,
                ingredientEn = suggestion.nameEn,
                selectedIngredientIds = listOf(suggestion.id),
                isCompoundIngredient = suggestion.isCompound,
                compoundComponents = suggestion.componentsText
            )
        }
        _ingredientSearchQuery.value = ""
    }

    fun addCustomIngredient(
        nameAr: String,
        nameEn: String,
        isCompound: Boolean,
        components: String
    ) {
        viewModelScope.launch {
            when (val res = repository.addCustomIngredient(nameAr, nameEn, isCompound, components)) {
                is RepoResult.Success -> {
                    val entity = res.data
                    _formDraft.update {
                        it.copy(
                            ingredientAr = entity.nameAr,
                            ingredientEn = entity.nameEn,
                            selectedIngredientIds = listOf(entity.id),
                            isCompoundIngredient = entity.isCompound,
                            compoundComponents = entity.componentsText
                        )
                    }
                    _ingredientSearchQuery.value = ""
                    _ingredientCount.value = repository.countActiveIngredients()
                    emitFeedback("تمت إضافة المادة العلمية بنجاح.")
                }
                is RepoResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
        }
    }

    fun addCustomUnit(symbol: String, nameAr: String, nameEn: String) {
        viewModelScope.launch {
            when (val res = repository.addCustomUnit(symbol, nameAr, nameEn)) {
                is RepoResult.Success -> {
                    _formDraft.update { it.copy(strengthUnit = res.data.symbol) }
                    emitFeedback("تمت إضافة وحدة القياس.")
                }
                is RepoResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
        }
    }

    fun addCustomDosageForm(nameAr: String, nameEn: String) {
        viewModelScope.launch {
            when (val res = repository.addCustomDosageForm(nameAr, nameEn)) {
                is RepoResult.Success -> {
                    _formDraft.update {
                        it.copy(
                            dosageFormId = res.data.id,
                            dosageFormAr = res.data.nameAr,
                            dosageFormEn = res.data.nameEn
                        )
                    }
                    emitFeedback("تمت إضافة الشكل العلاجي.")
                }
                is RepoResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
        }
    }

    // Media operations
    fun createTempCameraUri(): Pair<Uri, File> = repository.mediaStorage.createTempCameraUri()

    fun attachCameraImage(uri: Uri?, filePath: String?) {
        viewModelScope.launch {
            _isProcessingMedia.value = true
            when (val res = repository.mediaStorage.saveCompressedCameraImage(uri, filePath)) {
                is MediaOpResult.Success -> {
                    _formDraft.update {
                        it.copy(
                            imagePath = res.data.imagePath,
                            thumbnailPath = res.data.thumbnailPath
                        )
                    }
                    emitFeedback("تم حفظ صورة الصنف بنجاح بجودة عالية.")
                }
                is MediaOpResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
            _isProcessingMedia.value = false
        }
    }

    fun attachImageFromUri(uri: Uri, tempFileToClean: File? = null) {
        viewModelScope.launch {
            _isProcessingMedia.value = true
            when (val res = repository.mediaStorage.saveCompressedImageFromUri(uri)) {
                is MediaOpResult.Success -> {
                    _formDraft.update {
                        it.copy(
                            imagePath = res.data.imagePath,
                            thumbnailPath = res.data.thumbnailPath
                        )
                    }
                    emitFeedback("تم تجهيز صورة الصنف وحفظها داخليًا.")
                }
                is MediaOpResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
            tempFileToClean?.delete()
            _isProcessingMedia.value = false
        }
    }

    fun removeDraftImage() {
        _formDraft.update { it.copy(imagePath = null, thumbnailPath = null) }
    }

    fun attachAudioFromUri(uri: Uri) {
        viewModelScope.launch {
            _isProcessingMedia.value = true
            val maxMb = alertSettings.value.maxAudioSizeMb
            when (val res = repository.mediaStorage.copyAudioFromUri(uri, maxMb)) {
                is MediaOpResult.Success -> {
                    audioPlayer.stop()
                    _formDraft.update {
                        it.copy(
                            audioPath = res.data.audioPath,
                            audioFileName = res.data.fileName,
                            audioMimeType = res.data.mimeType,
                            audioSizeBytes = res.data.sizeBytes,
                            audioDurationMs = res.data.durationMs
                        )
                    }
                    emitFeedback("تم إرفاق الملف الصوتي بنجاح.")
                }
                is MediaOpResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
            _isProcessingMedia.value = false
        }
    }

    fun startAudioRecording() {
        audioPlayer.stop()
        val file = repository.mediaStorage.createNewRecordingFile()
        when (val res = voiceRecorder.startRecording(file)) {
            is MediaOpResult.Success -> {
                _isRecordingAudio.value = true
                _recordingSeconds.value = 0
                viewModelScope.launch {
                    while (_isRecordingAudio.value) {
                        kotlinx.coroutines.delay(1000)
                        if (_isRecordingAudio.value) {
                            _recordingSeconds.value += 1
                        }
                    }
                }
            }
            is MediaOpResult.Error -> emitFeedback(res.messageAr, isError = true)
        }
    }

    fun stopAudioRecordingAndSave() {
        if (!_isRecordingAudio.value) return
        _isRecordingAudio.value = false
        viewModelScope.launch {
            when (val res = voiceRecorder.stopRecording()) {
                is MediaOpResult.Success -> {
                    val info = repository.mediaStorage.inspectSavedAudioFile(
                        res.data,
                        displayName = "تسجيل صوتي (${_recordingSeconds.value} ث)"
                    )
                    _formDraft.update {
                        it.copy(
                            audioPath = info.audioPath,
                            audioFileName = info.fileName,
                            audioMimeType = info.mimeType,
                            audioSizeBytes = info.sizeBytes,
                            audioDurationMs = info.durationMs
                        )
                    }
                    emitFeedback("تم حفظ التسجيل الصوتي بنجاح.")
                }
                is MediaOpResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
        }
    }

    private fun stopRecordingIfActive() {
        if (_isRecordingAudio.value) {
            _isRecordingAudio.value = false
            voiceRecorder.stopAndDiscard()
        }
    }

    fun removeDraftAudio() {
        audioPlayer.stop()
        _formDraft.update {
            it.copy(
                audioPath = null,
                audioFileName = null,
                audioMimeType = null,
                audioSizeBytes = null,
                audioDurationMs = null
            )
        }
    }

    // Save / Delete Product
    fun saveCurrentProduct(onSaved: (Long) -> Unit) {
        if (_isSaving.value) return
        stopRecordingIfActive()
        viewModelScope.launch {
            _isSaving.value = true
            when (val res = repository.saveProduct(_formDraft.value)) {
                is RepoResult.Success -> {
                    emitFeedback("تم حفظ الصنف بنجاح.")
                    onSaved(res.data)
                }
                is RepoResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
            _isSaving.value = false
        }
    }

    fun deleteProduct(productId: Long, onDeleted: () -> Unit) {
        viewModelScope.launch {
            audioPlayer.stop()
            when (val res = repository.deleteProduct(productId)) {
                is RepoResult.Success -> {
                    removeProductFromSelection(productId)
                    emitFeedback("تم حذف الصنف وإلغاء تنبيهاته.")
                    onDeleted()
                }
                is RepoResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
        }
    }

    // Suppliers CRUD
    fun saveSupplier(
        id: Long = 0L,
        name: String,
        phone: String = "",
        managerPhone: String = "",
        salesPhone: String = "",
        warehousePhone: String = "",
        email: String = "",
        address: String = "",
        notes: String = "",
        selectInForm: Boolean = false,
        onSuccess: ((Long) -> Unit)? = null
    ) {
        viewModelScope.launch {
            when (val res = repository.saveSupplier(id, name, phone, managerPhone, salesPhone, warehousePhone, email, address, notes)) {
                is RepoResult.Success -> {
                    if (selectInForm) {
                        _formDraft.update { it.copy(supplierId = res.data) }
                    }
                    emitFeedback(if (id == 0L) "تمت إضافة المورد بنجاح." else "تم تحديث بيانات المورد.")
                    onSuccess?.invoke(res.data)
                }
                is RepoResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
        }
    }

    fun deleteSupplier(supplierId: Long, onRequireTransfer: (Int) -> Unit) {
        viewModelScope.launch {
            val linkedCount = repository.countProductsForSupplier(supplierId)
            if (linkedCount > 0) {
                onRequireTransfer(linkedCount)
                return@launch
            }
            when (val res = repository.deleteSupplier(supplierId)) {
                is RepoResult.Success -> emitFeedback("تم حذف المورد بنجاح.")
                is RepoResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
        }
    }

    fun transferAndDeleteSupplier(fromSupplierId: Long, toSupplierId: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            when (val res = repository.transferProductsAndDeleteSupplier(fromSupplierId, toSupplierId)) {
                is RepoResult.Success -> {
                    if (_inventorySupplierFilter.value == fromSupplierId) {
                        _inventorySupplierFilter.value = null
                    }
                    emitFeedback("تم نقل الأصناف وحذف المورد بنجاح.")
                    onDone()
                }
                is RepoResult.Error -> emitFeedback(res.messageAr, isError = true)
            }
        }
    }

    // === Single-Supplier Products & Direct Share ===
    fun observeProductsForSupplier(supplierId: Long): Flow<List<ProductListItem>> =
        repository.observeProducts(supplierId, "")

    fun observeSupplierById(supplierId: Long): Flow<SupplierEntity?> =
        allSuppliers.map { list -> list.firstOrNull { it.id == supplierId } }

    fun loadSupplierProductsIntoShareReview(
        supplierId: Long,
        supplierName: String,
        productIds: Collection<Long>? = null,
        onReady: () -> Unit
    ) {
        viewModelScope.launch {
            val items = if (productIds != null && productIds.isNotEmpty()) {
                repository.getProductsByIds(productIds).filter { it.product.supplierId == supplierId }
            } else {
                repository.observeProducts(supplierId, "").first()
            }
            if (items.isEmpty()) {
                emitFeedback("لا توجد أصناف مسجلة لهذا المورد للمشاركة.", isError = true)
                return@launch
            }
            _activeSavedListId.value = 0L
            _activeSavedListName.value = ""
            _selectedProductIds.value = LinkedHashSet(items.map { it.product.id })
            _reviewSearchQuery.value = ""
            _shareConfig.value = ShareExportConfig(
                reportTitle = "قائمة أصناف $supplierName",
                groupBySupplier = true,
                includeSupplierInfo = true,
                showImages = true
            )
            onReady()
        }
    }

    fun prepareSupplierShareBundle(
        supplierId: Long,
        supplierName: String,
        productIds: Collection<Long>? = null,
        onReady: (MultiProductShareBundle) -> Unit
    ) {
        viewModelScope.launch {
            val items = if (productIds != null && productIds.isNotEmpty()) {
                repository.getProductsByIds(productIds).filter { it.product.supplierId == supplierId }
            } else {
                repository.observeProducts(supplierId, "").first()
            }
            if (items.isEmpty()) {
                emitFeedback("لا توجد أصناف مسجلة لهذا المورد للمشاركة.", isError = true)
                return@launch
            }
            val cfg = ShareExportConfig(
                reportTitle = "قائمة أصناف $supplierName",
                groupBySupplier = true,
                includeSupplierInfo = true,
                showImages = true
            )
            onReady(MultiProductShareGrouping.groupBySupplier(items, cfg))
        }
    }

    // Settings & Alerts
    fun updateSettings(settings: ExpiryAlertSettingsEntity) {
        viewModelScope.launch {
            repository.updateSettings(settings)
            emitFeedback("تم حفظ إعدادات مراقبة الصلاحية وإعادة جدولة التنبيهات.")
        }
    }

    fun runManualExpiryCheck() {
        viewModelScope.launch {
            val count = repository.runManualExpiryCheck()
            val msg = if (count > 0) {
                "اكتمل الفحص وتم تسجيل $count تنبيه جديد."
            } else {
                "اكتمل الفحص — لا توجد تنبيهات جديدة حاليًا."
            }
            emitFeedback(msg)
        }
    }

    fun markNotificationRead(id: Long) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead()
            emitFeedback("تم تحديد جميع التنبيهات كمقروءة.")
        }
    }

    fun deleteNotification(id: Long) {
        viewModelScope.launch { repository.deleteNotification(id) }
    }

    fun clearReadNotifications() {
        viewModelScope.launch {
            repository.clearReadNotifications()
            emitFeedback("تم حذف التنبيهات المقروءة.")
        }
    }

    private fun emitFeedback(messageAr: String, isError: Boolean = false) {
        _feedback.tryEmit(UiFeedback(messageAr, isError))
    }

    override fun onCleared() {
        super.onCleared()
        stopRecordingIfActive()
        audioPlayer.releasePlayer()
    }

    class Factory(
        private val repository: NahbalRepository,
        private val voiceRecorder: VoiceRecorderHelper,
        private val preferences: AppPreferences
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NahbalViewModel(repository, voiceRecorder, preferences) as T
        }
    }
}
