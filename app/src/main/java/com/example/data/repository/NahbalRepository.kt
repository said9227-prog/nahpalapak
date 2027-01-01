package com.example.data.repository

import android.content.Context
import com.example.alerts.ExpiryNotificationManager
import com.example.data.local.ActiveIngredientEntity
import com.example.data.local.CurrencyEntity
import com.example.data.local.DosageFormEntity
import com.example.data.local.ExpiryAlertSettingsEntity
import com.example.data.local.IngredientAliasEntity
import com.example.data.local.IngredientSuggestion
import com.example.data.local.MeasurementUnitEntity
import com.example.data.local.NahbalDatabase
import com.example.data.local.NotificationHistoryEntity
import com.example.data.local.ProductEntity
import com.example.data.local.ProductFormDraft
import com.example.data.local.ProductListItem
import com.example.data.local.ProductMediaEntity
import com.example.data.local.ShareListEntity
import com.example.data.local.ShareListWithMeta
import com.example.data.local.ShareTemplateEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierWithCount
import com.example.media.MediaStorageManager
import com.example.data.local.OriginCountries
import com.example.search.AdvancedSearchFilter
import com.example.search.DosageFormFilterOption
import com.example.search.OriginFilterOption
import com.example.search.PharmaceuticalSearchEngine
import com.example.search.PharmaceuticalSearchResult
import com.example.search.StrengthParser
import com.example.util.FormatUtils
import com.example.util.TextNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ExperimentalCoroutinesApi

sealed class RepoResult<out T> {
    data class Success<T>(val data: T) : RepoResult<T>()
    data class Error(val messageAr: String) : RepoResult<Nothing>()
}

class NahbalRepository(
    private val context: Context,
    private val db: NahbalDatabase,
    val mediaStorage: MediaStorageManager
) {
    private val supplierDao = db.supplierDao()
    private val productDao = db.productDao()
    private val ingredientDao = db.activeIngredientDao()
    private val refDao = db.referenceDao()
    private val alertDao = db.alertDao()
    private val shareListDao = db.shareListDao()

    // Reactive streams
    fun observeSuppliersWithCount(): Flow<List<SupplierWithCount>> =
        supplierDao.observeSuppliersWithCount()

    fun observeAllSuppliers(): Flow<List<SupplierEntity>> =
        supplierDao.observeAllSuppliers()

    fun observeProducts(supplierId: Long?, rawQuery: String): Flow<List<ProductListItem>> =
        productDao.observeProducts(supplierId, TextNormalizer.normalize(rawQuery))

    /**
     * Dynamic Country of Origin options populated strictly from products actually stored in Room,
     * deduplicated bilingually across Arabic and English (e.g. "الهند" + "India" -> single entry).
     */
    fun observeAvailableOriginFilters(): Flow<List<OriginFilterOption>> =
        productDao.observeDistinctOriginCounts().map { rows ->
            val merged = LinkedHashMap<String, OriginFilterOption>()
            rows.forEach { row ->
                val raw = row.countryOfOrigin.trim()
                if (raw.isEmpty()) return@forEach
                val opt = OriginCountries.findOption(raw)
                val key = opt?.nameEn?.lowercase() ?: TextNormalizer.normalize(raw)
                val existing = merged[key]
                if (existing == null) {
                    merged[key] = OriginFilterOption(
                        nameAr = opt?.nameAr ?: raw,
                        nameEn = opt?.nameEn ?: raw,
                        flag = opt?.flag.orEmpty(),
                        productCount = row.productCount
                    )
                } else {
                    merged[key] = existing.copy(productCount = existing.productCount + row.productCount)
                }
            }
            merged.values.sortedWith(
                compareByDescending<OriginFilterOption> { it.productCount }
                    .thenBy { it.nameAr }
            )
        }.flowOn(Dispatchers.Default)

    /**
     * Dynamic Dosage Form options strictly linked to registered products (via FK or stored label),
     * deduplicated and sorted by usage count.
     */
    fun observeAvailableDosageFormFilters(): Flow<List<DosageFormFilterOption>> =
        productDao.observeActiveDosageFormCounts().map { rows ->
            val merged = LinkedHashMap<String, DosageFormFilterOption>()
            rows.forEach { row ->
                val ar = row.nameAr.trim()
                val en = row.nameEn.trim()
                if (ar.isEmpty() && en.isEmpty()) return@forEach
                val key = row.dosageFormId?.let { "id:$it" } ?: "lbl:${TextNormalizer.normalize(ar.ifEmpty { en })}"
                val existing = merged[key]
                if (existing == null) {
                    merged[key] = DosageFormFilterOption(
                        dosageFormId = row.dosageFormId,
                        nameAr = ar.ifEmpty { en },
                        nameEn = en.ifEmpty { ar },
                        productCount = row.productCount
                    )
                } else {
                    merged[key] = existing.copy(productCount = existing.productCount + row.productCount)
                }
            }
            merged.values.sortedWith(
                compareByDescending<DosageFormFilterOption> { it.productCount }
                    .thenBy { it.nameAr }
            )
        }.flowOn(Dispatchers.Default)

    /**
     * Executes indexed SQL pre-filtering (supplier + country of origin + dosage form) followed by
     * precision smart search ranking (bilingual, space-insensitive, strict strength equivalence,
     * conservative bounded fuzzy fallback) completely off the Main Thread.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeSmartSearchResults(filter: AdvancedSearchFilter): Flow<PharmaceuticalSearchResult> {
        val originAr = filter.originCountry?.nameAr?.trim().orEmpty()
        val originEn = filter.originCountry?.nameEn?.trim().orEmpty()
        val dosageFormId = filter.dosageForm?.dosageFormId
        val dosageFormAr = filter.dosageForm?.nameAr?.trim().orEmpty()
        val dosageFormEn = filter.dosageForm?.nameEn?.trim().orEmpty()

        return productDao.observeFilteredCandidates(
            supplierId = filter.supplierId,
            originAr = originAr,
            originEn = originEn,
            dosageFormId = dosageFormId,
            dosageFormAr = dosageFormAr,
            dosageFormEn = dosageFormEn
        ).mapLatest { candidates ->
            val parsed = StrengthParser.parseFromQuery(filter.query)
            val aliasIds = if (parsed.normalizedText.length >= 2) {
                productDao.findProductIdsByIngredientAlias(parsed.normalizedText).toSet()
            } else {
                emptySet()
            }
            PharmaceuticalSearchEngine.search(
                candidates = candidates,
                filter = filter,
                aliasMatchedProductIds = aliasIds
            )
        }.flowOn(Dispatchers.Default)
    }

    fun observeProductById(productId: Long): Flow<ProductListItem?> =
        productDao.observeProductById(productId)

    suspend fun getProductsByIds(productIds: Collection<Long>): List<ProductListItem> =
        withContext(Dispatchers.IO) {
            val ids = productIds.distinct()
            if (ids.isEmpty()) emptyList() else productDao.getProductsByIds(ids)
        }

    fun observeProductsByIds(productIds: Collection<Long>): Flow<List<ProductListItem>> {
        val ids = productIds.distinct()
        return if (ids.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyList())
        else productDao.observeProductsByIds(ids)
    }

    fun observeProductIngredients(productId: Long): Flow<List<ActiveIngredientEntity>> =
        productDao.observeIngredientsForProduct(productId)

    fun observeUnits(): Flow<List<MeasurementUnitEntity>> = refDao.observeUnits()
    fun observeDosageForms(): Flow<List<DosageFormEntity>> = refDao.observeDosageForms()
    fun observeCurrencies(): Flow<List<CurrencyEntity>> = refDao.observeCurrencies()

    fun observeSettings(): Flow<ExpiryAlertSettingsEntity> =
        alertDao.observeSettings().map { it ?: ExpiryAlertSettingsEntity() }

    fun observeNotificationHistory(
        unreadOnly: Boolean = false,
        supplierId: Long? = null,
        alertLevel: String? = null
    ): Flow<List<NotificationHistoryEntity>> =
        alertDao.observeHistory(unreadOnly, supplierId, alertLevel)

    fun observeUnreadNotificationCount(): Flow<Int> = alertDao.observeUnreadCount()

    // Suppliers
    suspend fun saveSupplier(
        id: Long = 0L,
        name: String,
        phone: String = "",
        managerPhone: String = "",
        salesPhone: String = "",
        warehousePhone: String = "",
        email: String = "",
        address: String = "",
        notes: String = ""
    ): RepoResult<Long> = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return@withContext RepoResult.Error("يرجى إدخال اسم المورد.")
        }
        val cleanMain = com.example.contacts.ContactsHelper.cleanPhoneNumber(phone)
        val cleanManager = com.example.contacts.ContactsHelper.cleanPhoneNumber(managerPhone)
        val cleanSales = com.example.contacts.ContactsHelper.cleanPhoneNumber(salesPhone)
        val cleanWarehouse = com.example.contacts.ContactsHelper.cleanPhoneNumber(warehousePhone)
        try {
            val now = System.currentTimeMillis()
            val savedId = if (id == 0L) {
                supplierDao.insertSupplier(
                    SupplierEntity(
                        name = trimmed,
                        normalizedName = TextNormalizer.normalize(trimmed),
                        phone = cleanMain,
                        managerPhone = cleanManager,
                        salesPhone = cleanSales,
                        warehousePhone = cleanWarehouse,
                        email = email.trim(),
                        address = address.trim(),
                        notes = notes.trim(),
                        createdAt = now,
                        updatedAt = now
                    )
                )
            } else {
                val existing = supplierDao.getSupplierById(id)
                    ?: return@withContext RepoResult.Error("المورد غير موجود.")
                supplierDao.updateSupplier(
                    existing.copy(
                        name = trimmed,
                        normalizedName = TextNormalizer.normalize(trimmed),
                        phone = cleanMain,
                        managerPhone = cleanManager,
                        salesPhone = cleanSales,
                        email = email.trim(),
                        address = address.trim(),
                        notes = notes.trim(),
                        updatedAt = now
                    )
                )
                id
            }
            // Refresh notifications snapshot on next check if needed
            RepoResult.Success(savedId)
        } catch (_: Exception) {
            RepoResult.Error("تعذر حفظ بيانات المورد. يرجى المحاولة مرة أخرى.")
        }
    }

    suspend fun countProductsForSupplier(supplierId: Long): Int = withContext(Dispatchers.IO) {
        supplierDao.countProductsForSupplier(supplierId)
    }

    suspend fun deleteSupplier(supplierId: Long): RepoResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val count = supplierDao.countProductsForSupplier(supplierId)
            if (count > 0) {
                return@withContext RepoResult.Error(
                    "لا يمكن حذف هذا المورد لوجود $count صنف مرتبط به. انقل الأصناف إلى مورد آخر أولًا."
                )
            }
            supplierDao.deleteSupplierById(supplierId)
            RepoResult.Success(Unit)
        } catch (_: Exception) {
            RepoResult.Error("تعذر حذف المورد لوجود سجلات مرتبطة به.")
        }
    }

    suspend fun transferProductsAndDeleteSupplier(
        fromSupplierId: Long,
        toSupplierId: Long
    ): RepoResult<Unit> = withContext(Dispatchers.IO) {
        if (fromSupplierId == toSupplierId) {
            return@withContext RepoResult.Error("يرجى اختيار مورد آخر مختلف لنقل الأصناف إليه.")
        }
        try {
            supplierDao.transferAndDeleteSupplier(fromSupplierId, toSupplierId)
            ExpiryNotificationManager.enqueueImmediateCheck(context)
            RepoResult.Success(Unit)
        } catch (_: Exception) {
            RepoResult.Error("تعذر نقل الأصناف وحذف المورد.")
        }
    }

    // Active Ingredients autocomplete & custom additions
    suspend fun searchIngredients(query: String, limit: Int = 25): List<IngredientSuggestion> =
        withContext(Dispatchers.IO) {
            val norm = TextNormalizer.normalize(query)
            if (norm.isEmpty()) return@withContext emptyList()
            ingredientDao.search(norm, limit)
        }

    suspend fun countActiveIngredients(): Int = withContext(Dispatchers.IO) {
        ingredientDao.countAll()
    }

    suspend fun addCustomIngredient(
        nameAr: String,
        nameEn: String,
        isCompound: Boolean = false,
        componentsText: String = ""
    ): RepoResult<ActiveIngredientEntity> = withContext(Dispatchers.IO) {
        val en = nameEn.trim()
        val ar = nameAr.trim()
        if (en.isEmpty() && ar.isEmpty()) {
            return@withContext RepoResult.Error("يرجى إدخال اسم المادة العلمية بالعربية أو الإنجليزية.")
        }
        val finalEn = en.ifEmpty { ar }
        val finalAr = ar.ifEmpty { en }
        val normEn = TextNormalizer.normalize(finalEn)
        try {
            val existing = ingredientDao.findByNormalizedEn(normEn)
            if (existing != null) return@withContext RepoResult.Success(existing)
            val entity = ActiveIngredientEntity(
                nameEn = finalEn,
                nameAr = finalAr,
                normalizedEn = normEn,
                normalizedAr = TextNormalizer.normalize(finalAr),
                isCompound = isCompound,
                componentsText = componentsText.trim(),
                isCustom = true
            )
            val id = ingredientDao.insertOne(entity)
            val resolved = if (id > 0L) entity.copy(id = id) else ingredientDao.findByNormalizedEn(normEn)!!
            RepoResult.Success(resolved)
        } catch (_: Exception) {
            RepoResult.Error("تعذر إضافة المادة العلمية الجديدة.")
        }
    }

    // Custom Measurement Units & Dosage Forms
    suspend fun addCustomUnit(symbol: String, nameAr: String, nameEn: String): RepoResult<MeasurementUnitEntity> =
        withContext(Dispatchers.IO) {
            val sym = symbol.trim()
            if (sym.isEmpty()) return@withContext RepoResult.Error("يرجى إدخال رمز الوحدة.")
            try {
                val unit = MeasurementUnitEntity(
                    symbol = sym,
                    nameAr = nameAr.trim().ifEmpty { sym },
                    nameEn = nameEn.trim().ifEmpty { sym },
                    sortOrder = 200,
                    isCompound = sym.contains("/"),
                    isCustom = true
                )
                val id = refDao.insertUnit(unit)
                RepoResult.Success(unit.copy(id = id))
            } catch (_: Exception) {
                RepoResult.Error("تعذر إضافة وحدة القياس.")
            }
        }

    suspend fun addCustomDosageForm(nameAr: String, nameEn: String): RepoResult<DosageFormEntity> =
        withContext(Dispatchers.IO) {
            val ar = nameAr.trim()
            val en = nameEn.trim()
            if (ar.isEmpty() && en.isEmpty()) {
                return@withContext RepoResult.Error("يرجى إدخال اسم الشكل العلاجي.")
            }
            try {
                val form = DosageFormEntity(
                    nameEn = en.ifEmpty { ar },
                    nameAr = ar.ifEmpty { en },
                    sortOrder = 200,
                    isCustom = true
                )
                val id = refDao.insertDosageForm(form)
                RepoResult.Success(form.copy(id = id))
            } catch (_: Exception) {
                RepoResult.Error("تعذر إضافة الشكل العلاجي.")
            }
        }

    // Products
    suspend fun loadDraftForEdit(productId: Long): ProductFormDraft? = withContext(Dispatchers.IO) {
        val product = productDao.getProductById(productId) ?: return@withContext null
        val ingIds = productDao.getIngredientIdsForProduct(productId)
        ProductFormDraft(
            id = product.id,
            supplierId = product.supplierId,
            nameAr = product.nameAr,
            nameEn = product.nameEn,
            strengthValueText = product.strengthValue?.let { FormatUtils.formatNumber(it) }.orEmpty(),
            strengthUnit = product.strengthUnit ?: "mg",
            ingredientAr = product.ingredientAr,
            ingredientEn = product.ingredientEn,
            selectedIngredientIds = ingIds,
            isCompoundIngredient = product.isCompoundIngredient,
            compoundComponents = product.compoundComponents,
            quantityText = FormatUtils.formatNumber(product.quantity),
            dosageFormId = product.dosageFormId,
            dosageFormAr = product.dosageFormAr,
            dosageFormEn = product.dosageFormEn,
            priceText = FormatUtils.formatNumber(product.price),
            currencyCode = product.currencyCode,
            expiryDateEpochDay = product.expiryDateEpochDay,
            quotationDateEpochDay = product.quotationDateEpochDay,
            manufacturer = product.manufacturer,
            countryOfOrigin = product.countryOfOrigin,
            imagePath = product.imagePath,
            thumbnailPath = product.thumbnailPath,
            audioPath = product.audioPath,
            audioFileName = product.audioFileName,
            audioMimeType = product.audioMimeType,
            audioSizeBytes = product.audioSizeBytes,
            audioDurationMs = product.audioDurationMs,
            notes = product.notes
        )
    }

    suspend fun saveProduct(draft: ProductFormDraft): RepoResult<Long> = withContext(Dispatchers.IO) {
        val supplierId = draft.supplierId
            ?: return@withContext RepoResult.Error("يرجى اختيار المورد أولًا.")
        val nameAr = draft.nameAr.trim()
        val nameEn = draft.nameEn.trim()
        if (nameAr.isEmpty() && nameEn.isEmpty()) {
            return@withContext RepoResult.Error("يرجى إدخال اسم الصنف باللغة العربية أو الإنجليزية.")
        }

        val strengthVal = if (draft.strengthValueText.isBlank()) {
            null
        } else {
            val parsed = FormatUtils.parseFlexibleNumber(draft.strengthValueText)
                ?: return@withContext RepoResult.Error("قيمة تركيز العلاج غير صالحة.")
            if (parsed <= 0.0) {
                return@withContext RepoResult.Error("يجب أن يكون تركيز العلاج أكبر من الصفر.")
            }
            parsed
        }
        val strengthUnit = if (strengthVal != null) {
            draft.strengthUnit.trim().ifEmpty {
                return@withContext RepoResult.Error("يرجى اختيار وحدة قياس التركيز.")
            }
        } else {
            draft.strengthUnit.trim().takeIf { it.isNotEmpty() }
        }

        val quantity = if (draft.quantityText.isBlank()) {
            0.0
        } else {
            val parsed = FormatUtils.parseFlexibleNumber(draft.quantityText)
                ?: return@withContext RepoResult.Error("قيمة الكمية غير صالحة.")
            if (parsed < 0.0) {
                return@withContext RepoResult.Error("لا يمكن أن تكون الكمية سالبة.")
            }
            parsed
        }

        val price = if (draft.priceText.isBlank()) {
            0.0
        } else {
            val parsed = FormatUtils.parseFlexibleNumber(draft.priceText)
                ?: return@withContext RepoResult.Error("قيمة السعر غير صالحة.")
            if (parsed < 0.0) {
                return@withContext RepoResult.Error("لا يمكن أن يكون السعر سالبًا.")
            }
            parsed
        }

        val supplier = supplierDao.getSupplierById(supplierId)
            ?: return@withContext RepoResult.Error("المورد المختار غير موجود.")

        val aliases = if (draft.selectedIngredientIds.isNotEmpty()) {
            ingredientDao.getAliasesForIngredients(draft.selectedIngredientIds)
        } else {
            emptyList()
        }

        val existing = if (draft.id != 0L) productDao.getProductById(draft.id) else null
        val now = System.currentTimeMillis()
        val searchIndex = TextNormalizer.buildProductSearchIndex(
            nameAr = nameAr,
            nameEn = nameEn,
            ingredientAr = draft.ingredientAr,
            ingredientEn = draft.ingredientEn,
            strengthValue = strengthVal,
            strengthUnit = strengthUnit,
            supplierName = "${supplier.name} ${draft.countryOfOrigin}",
            aliases = aliases,
            manufacturer = draft.manufacturer
        )

        val entity = ProductEntity(
            id = draft.id,
            supplierId = supplierId,
            nameAr = nameAr,
            nameEn = nameEn,
            normalizedSearch = searchIndex,
            strengthValue = strengthVal,
            strengthUnit = strengthUnit,
            ingredientAr = draft.ingredientAr.trim(),
            ingredientEn = draft.ingredientEn.trim(),
            isCompoundIngredient = draft.isCompoundIngredient,
            compoundComponents = draft.compoundComponents.trim(),
            quantity = quantity,
            dosageFormId = draft.dosageFormId,
            dosageFormAr = draft.dosageFormAr.trim(),
            dosageFormEn = draft.dosageFormEn.trim(),
            price = price,
            currencyCode = draft.currencyCode.ifBlank { "YER" },
            expiryDateEpochDay = draft.expiryDateEpochDay,
            quotationDateEpochDay = draft.quotationDateEpochDay,
            manufacturer = draft.manufacturer.trim(),
            countryOfOrigin = draft.countryOfOrigin.trim(),
            imagePath = draft.imagePath,
            thumbnailPath = draft.thumbnailPath,
            audioPath = draft.audioPath,
            audioFileName = draft.audioFileName,
            audioMimeType = draft.audioMimeType,
            audioSizeBytes = draft.audioSizeBytes,
            audioDurationMs = draft.audioDurationMs,
            notes = draft.notes.trim(),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )

        val mediaRecords = mutableListOf<ProductMediaEntity>()
        if (!draft.imagePath.isNullOrBlank()) {
            mediaRecords += ProductMediaEntity(
                productId = draft.id,
                mediaType = "IMAGE",
                filePath = draft.imagePath,
                mimeType = "image/jpeg"
            )
        }
        if (!draft.audioPath.isNullOrBlank()) {
            mediaRecords += ProductMediaEntity(
                productId = draft.id,
                mediaType = "AUDIO",
                filePath = draft.audioPath,
                fileName = draft.audioFileName.orEmpty(),
                mimeType = draft.audioMimeType.orEmpty(),
                sizeBytes = draft.audioSizeBytes ?: 0L,
                durationMs = draft.audioDurationMs ?: 0L
            )
        }

        try {
            val savedId = productDao.saveProductWithLinks(
                product = entity,
                ingredientIds = draft.selectedIngredientIds,
                mediaList = mediaRecords
            )

            // Clean up replaced old media files if no longer referenced anywhere
            if (existing != null) {
                if (existing.imagePath != draft.imagePath && !existing.imagePath.isNullOrBlank()) {
                    if (productDao.countImageReferences(existing.imagePath) == 0) {
                        mediaStorage.deleteFileQuietly(existing.imagePath)
                    }
                }
                if (existing.thumbnailPath != draft.thumbnailPath && !existing.thumbnailPath.isNullOrBlank()) {
                    if (productDao.countImageReferences(existing.thumbnailPath) == 0) {
                        mediaStorage.deleteFileQuietly(existing.thumbnailPath)
                    }
                }
                if (existing.audioPath != draft.audioPath && !existing.audioPath.isNullOrBlank()) {
                    if (productDao.countAudioReferences(existing.audioPath) == 0) {
                        mediaStorage.deleteFileQuietly(existing.audioPath)
                    }
                }
            }

            // Re-evaluate expiry schedule & alerts immediately whenever product or expiry date changes
            alertDao.deleteScheduledForProduct(savedId)
            ExpiryNotificationManager.enqueueImmediateCheck(context)

            RepoResult.Success(savedId)
        } catch (_: Exception) {
            RepoResult.Error("تعذر حفظ بيانات الصنف في قاعدة البيانات.")
        }
    }

    suspend fun deleteProduct(productId: Long): RepoResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val product = productDao.getProductById(productId)
                ?: return@withContext RepoResult.Error("الصنف غير موجود.")

            // Cancel scheduled alerts and remove product (CASCADE removes links & alert history)
            alertDao.deleteScheduledForProduct(productId)
            productDao.deleteProductById(productId)

            // Clean up media files only if unused by any other record
            if (!product.imagePath.isNullOrBlank() && productDao.countImageReferences(product.imagePath) == 0) {
                mediaStorage.deleteFileQuietly(product.imagePath)
            }
            if (!product.thumbnailPath.isNullOrBlank() && productDao.countImageReferences(product.thumbnailPath) == 0) {
                mediaStorage.deleteFileQuietly(product.thumbnailPath)
            }
            if (!product.audioPath.isNullOrBlank() && productDao.countAudioReferences(product.audioPath) == 0) {
                mediaStorage.deleteFileQuietly(product.audioPath)
            }

            ExpiryNotificationManager.enqueueImmediateCheck(context)
            RepoResult.Success(Unit)
        } catch (_: Exception) {
            RepoResult.Error("تعذر حذف الصنف. يرجى المحاولة مرة أخرى.")
        }
    }

    // Settings & Alerts
    suspend fun updateSettings(settings: ExpiryAlertSettingsEntity) = withContext(Dispatchers.IO) {
        alertDao.upsertSettings(settings.copy(id = 1, updatedAt = System.currentTimeMillis()))
        ExpiryNotificationManager.enqueueImmediateCheck(context)
    }

    suspend fun runManualExpiryCheck(): Int = withContext(Dispatchers.IO) {
        ExpiryNotificationManager.evaluateAndDispatchAlerts(context)
    }

    suspend fun markNotificationRead(id: Long) = withContext(Dispatchers.IO) {
        alertDao.markRead(id)
    }

    suspend fun markAllNotificationsRead() = withContext(Dispatchers.IO) {
        alertDao.markAllRead()
    }

    suspend fun deleteNotification(id: Long) = withContext(Dispatchers.IO) {
        alertDao.deleteHistoryById(id)
    }

    suspend fun clearReadNotifications() = withContext(Dispatchers.IO) {
        alertDao.clearReadHistory()
    }

    // === Saved Share Lists & Reusable Templates ===
    fun observeShareListsWithMeta(): Flow<List<ShareListWithMeta>> =
        shareListDao.observeShareListsWithMeta()

    fun observeShareTemplates(): Flow<List<ShareTemplateEntity>> =
        shareListDao.observeTemplates()

    suspend fun ensureBuiltInShareTemplates() = withContext(Dispatchers.IO) {
        if (shareListDao.countTemplates() > 0) return@withContext
        shareListDao.insertTemplates(
            listOf(
                ShareTemplateEntity(
                    name = "طلبية شراء موردين",
                    defaultTitle = "طلبية شراء أصناف دوائية",
                    defaultNotes = "يرجى تأكيد التوفر والأسعار وتاريخ الصلاحية قبل التجهيز.",
                    layoutMode = "DETAILED",
                    sortOrder = "SUPPLIER",
                    groupBySupplier = true,
                    showStrength = true,
                    showIngredient = true,
                    showDosageForm = true,
                    showQuantity = true,
                    showPrice = true,
                    showExpiry = true,
                    showOrigin = true,
                    showNotes = true,
                    showTotals = true,
                    isBuiltIn = true
                ),
                ShareTemplateEntity(
                    name = "قائمة أسعار للعميل",
                    defaultTitle = "قائمة أسعار الأصناف المتوفرة",
                    defaultNotes = "الأسعار قابلة للتغيير حسب الكميات المتاحة.",
                    layoutMode = "COMPACT",
                    sortOrder = "NAME",
                    groupBySupplier = false,
                    showStrength = true,
                    showIngredient = false,
                    showDosageForm = true,
                    showQuantity = false,
                    showPrice = true,
                    showExpiry = false,
                    showOrigin = true,
                    showNotes = false,
                    showTotals = false,
                    isBuiltIn = true
                ),
                ShareTemplateEntity(
                    name = "تقرير صلاحية ومخزون",
                    defaultTitle = "تقرير الأصناف القريبة من الانتهاء",
                    defaultNotes = "يرجى مراجعة التواريخ وترتيب أولوية الصرف أو الإرجاع.",
                    layoutMode = "DETAILED",
                    sortOrder = "EXPIRY_ASC",
                    groupBySupplier = true,
                    showStrength = true,
                    showIngredient = true,
                    showDosageForm = true,
                    showQuantity = true,
                    showPrice = true,
                    showExpiry = true,
                    showOrigin = false,
                    showNotes = true,
                    showTotals = true,
                    isBuiltIn = true
                )
            )
        )
    }

    suspend fun saveShareList(
        entity: ShareListEntity,
        orderedProductIds: List<Long>
    ): RepoResult<Long> = withContext(Dispatchers.IO) {
        if (entity.name.isBlank()) {
            return@withContext RepoResult.Error("يرجى إدخال اسم للقائمة.")
        }
        try {
            val id = shareListDao.saveListWithItems(entity, orderedProductIds)
            RepoResult.Success(id)
        } catch (_: Exception) {
            RepoResult.Error("تعذر حفظ قائمة المشاركة في قاعدة البيانات.")
        }
    }

    suspend fun loadShareListWithIds(listId: Long): Pair<ShareListEntity, List<Long>>? =
        withContext(Dispatchers.IO) {
            val entity = shareListDao.getShareListById(listId) ?: return@withContext null
            val ids = shareListDao.getProductIdsForList(listId)
            entity to ids
        }

    suspend fun deleteShareList(listId: Long): RepoResult<Unit> = withContext(Dispatchers.IO) {
        try {
            shareListDao.deleteShareListById(listId)
            RepoResult.Success(Unit)
        } catch (_: Exception) {
            RepoResult.Error("تعذر حذف القائمة.")
        }
    }

    suspend fun duplicateShareList(listId: Long): RepoResult<Long> = withContext(Dispatchers.IO) {
        try {
            val orig = shareListDao.getShareListById(listId)
                ?: return@withContext RepoResult.Error("القائمة غير موجودة.")
            val ids = shareListDao.getProductIdsForList(listId)
            val now = System.currentTimeMillis()
            val copy = orig.copy(
                id = 0L,
                name = "${orig.name} (نسخة)",
                createdAt = now,
                updatedAt = now
            )
            RepoResult.Success(shareListDao.saveListWithItems(copy, ids))
        } catch (_: Exception) {
            RepoResult.Error("تعذر نسخ القائمة.")
        }
    }

    suspend fun renameShareList(listId: Long, newName: String): RepoResult<Unit> =
        withContext(Dispatchers.IO) {
            val trimmed = newName.trim()
            if (trimmed.isEmpty()) return@withContext RepoResult.Error("يرجى إدخال اسم صحيح.")
            try {
                val orig = shareListDao.getShareListById(listId)
                    ?: return@withContext RepoResult.Error("القائمة غير موجودة.")
                shareListDao.updateShareList(orig.copy(name = trimmed, updatedAt = System.currentTimeMillis()))
                RepoResult.Success(Unit)
            } catch (_: Exception) {
                RepoResult.Error("تعذر إعادة تسمية القائمة.")
            }
        }

    suspend fun saveCustomTemplate(template: ShareTemplateEntity): RepoResult<Long> =
        withContext(Dispatchers.IO) {
            if (template.name.isBlank()) {
                return@withContext RepoResult.Error("يرجى إدخال اسم للقالب.")
            }
            try {
                RepoResult.Success(shareListDao.insertTemplate(template.copy(isBuiltIn = false)))
            } catch (_: Exception) {
                RepoResult.Error("تعذر حفظ القالب.")
            }
        }

    suspend fun deleteCustomTemplate(templateId: Long) = withContext(Dispatchers.IO) {
        shareListDao.deleteCustomTemplateById(templateId)
    }
}
