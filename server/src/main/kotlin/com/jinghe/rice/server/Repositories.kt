package com.jinghe.rice.server

import com.jinghe.rice.shared.model.AddressDto
import com.jinghe.rice.shared.model.AddressUpsertRequest
import com.jinghe.rice.shared.model.CategoryDto
import com.jinghe.rice.shared.model.CategoryUpsertRequest
import com.jinghe.rice.shared.model.ListingState
import com.jinghe.rice.shared.model.ProductDto
import com.jinghe.rice.shared.model.ProductImageDto
import com.jinghe.rice.shared.model.ProductUpsertRequest
import com.jinghe.rice.shared.model.SkuDto
import com.jinghe.rice.shared.model.SkuUpsertRequest
import com.jinghe.rice.shared.model.StoreConfigDto
import java.sql.Connection
import java.sql.ResultSet
import java.util.UUID

class CatalogRepository(private val database: Database) {
    fun categories(): List<CategoryDto> = database.connection().use { connection ->
        connection.prepareStatement(
            "SELECT id, name, sort_order FROM category ORDER BY sort_order, created_at",
        ).use { statement ->
            statement.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(CategoryDto(rs.getString("id"), rs.getString("name"), rs.getInt("sort_order")))
                    }
                }
            }
        }
    }

    fun createCategory(request: CategoryUpsertRequest): CategoryDto = database.transaction { connection ->
        validateCategory(request)
        ensureCategoryNameAvailable(connection, request.name.trim())
        val id = UUID.randomUUID().toString()
        connection.prepareStatement(
            "INSERT INTO category(id, name, sort_order, created_at) VALUES (?, ?, ?, ?)",
        ).use {
            it.setString(1, id)
            it.setString(2, request.name.trim())
            it.setInt(3, request.sortOrder)
            it.setString(4, nowIso())
            it.executeUpdate()
        }
        CategoryDto(id, request.name.trim(), request.sortOrder)
    }

    fun updateCategory(id: String, request: CategoryUpsertRequest): CategoryDto =
        database.transaction { connection ->
            validateCategory(request)
            ensureCategoryNameAvailable(connection, request.name.trim(), excludingId = id)
            val changed = connection.prepareStatement(
                "UPDATE category SET name = ?, sort_order = ? WHERE id = ?",
            ).use {
                it.setString(1, request.name.trim())
                it.setInt(2, request.sortOrder)
                it.setString(3, id)
                it.executeUpdate()
            }
            if (changed == 0) throw notFound("分类不存在")
            CategoryDto(id, request.name.trim(), request.sortOrder)
        }

    fun deleteCategory(id: String) {
        database.transaction { connection ->
            connection.prepareStatement("DELETE FROM category WHERE id = ?").use {
                it.setString(1, id)
                if (it.executeUpdate() == 0) throw notFound("分类不存在")
            }
        }
    }

    fun products(customerVisibleOnly: Boolean): List<ProductDto> = database.connection().use { connection ->
        val sql = if (customerVisibleOnly) {
            """
            SELECT s.*, c.name AS category_name
            FROM spu s LEFT JOIN category c ON c.id = s.category_id
            WHERE s.archived = 0 AND EXISTS(
                SELECT 1 FROM sku k
                WHERE k.spu_id = s.id
                    AND (
                        (k.listing_state = 'ON_SALE' AND k.stock > 0)
                        OR k.listing_state = 'SOLD_OUT'
                    )
            )
            ORDER BY s.created_at DESC
            """.trimIndent()
        } else {
            """
            SELECT s.*, c.name AS category_name
            FROM spu s LEFT JOIN category c ON c.id = s.category_id
            ORDER BY s.archived, s.created_at DESC
            """.trimIndent()
        }
        connection.prepareStatement(sql).use { statement ->
            statement.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(readProduct(connection, rs, customerVisibleOnly))
                }
            }
        }
    }

    fun product(id: String, customerVisibleOnly: Boolean): ProductDto {
        database.connection().use { connection ->
            val where = if (customerVisibleOnly) "AND s.archived = 0" else ""
            connection.prepareStatement(
                """
                SELECT s.*, c.name AS category_name
                FROM spu s LEFT JOIN category c ON c.id = s.category_id
                WHERE s.id = ? $where
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, id)
                statement.executeQuery().use { rs ->
                    if (!rs.next()) throw notFound("商品不存在")
                    return readProduct(connection, rs, customerVisibleOnly)
                }
            }
        }
    }

    fun createProduct(request: ProductUpsertRequest): ProductDto = database.transaction { connection ->
        validateProduct(request)
        validateCategoryReference(connection, request.categoryId)
        val id = UUID.randomUUID().toString()
        connection.prepareStatement(
            """
            INSERT INTO spu(
                id, name, description, origin, shelf_life, storage, category_id,
                archived, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, ?)
            """.trimIndent(),
        ).use {
            it.setString(1, id)
            it.setString(2, request.name.trim())
            it.setString(3, request.description.trim())
            it.setString(4, request.origin.trim())
            it.setString(5, request.shelfLife.trim())
            it.setString(6, request.storage.trim())
            it.setString(7, request.categoryId)
            it.setString(8, nowIso())
            it.setString(9, nowIso())
            it.executeUpdate()
        }
        request.skus.forEach { insertSku(connection, id, it) }
        loadProductTx(connection, id)
    }

    fun updateProduct(id: String, request: ProductUpsertRequest): ProductDto = database.transaction { connection ->
        validateProduct(request)
        validateCategoryReference(connection, request.categoryId)
        val changed = connection.prepareStatement(
            """
            UPDATE spu SET name = ?, description = ?, origin = ?, shelf_life = ?,
                storage = ?, category_id = ?, updated_at = ?
            WHERE id = ? AND archived = 0
            """.trimIndent(),
        ).use {
            it.setString(1, request.name.trim())
            it.setString(2, request.description.trim())
            it.setString(3, request.origin.trim())
            it.setString(4, request.shelfLife.trim())
            it.setString(5, request.storage.trim())
            it.setString(6, request.categoryId)
            it.setString(7, nowIso())
            it.setString(8, id)
            it.executeUpdate()
        }
        if (changed == 0) throw notFound("商品不存在或已归档")

        val requestedIds = request.skus.mapNotNull { it.id }.toSet()
        val existingIds = connection.prepareStatement("SELECT id FROM sku WHERE spu_id = ?").use {
            it.setString(1, id)
            it.executeQuery().use { rs ->
                buildSet { while (rs.next()) add(rs.getString(1)) }
            }
        }
        existingIds.filterNot { it in requestedIds }.forEach { removedId ->
            val referenced = connection.prepareStatement(
                "SELECT COUNT(*) FROM order_item WHERE sku_id = ?",
            ).use {
                it.setString(1, removedId)
                it.executeQuery().use { rs -> rs.next(); rs.getInt(1) }
            }
            if (referenced > 0) {
                connection.prepareStatement(
                    """
                    UPDATE sku SET listing_state = 'MANUAL_OFF',
                        off_shelf_reason = '规格已停用（历史订单仍在引用）', updated_at = ?
                    WHERE id = ? AND spu_id = ?
                    """.trimIndent(),
                ).use {
                    it.setString(1, nowIso())
                    it.setString(2, removedId)
                    it.setString(3, id)
                    it.executeUpdate()
                }
            } else {
                connection.prepareStatement("DELETE FROM sku WHERE id = ? AND spu_id = ?").use {
                    it.setString(1, removedId)
                    it.setString(2, id)
                    it.executeUpdate()
                }
            }
        }
        request.skus.forEach { sku ->
            if (sku.id == null || sku.id !in existingIds) insertSku(connection, id, sku)
            else updateSku(connection, sku)
        }
        loadProductTx(connection, id)
    }

    fun setListing(productId: String, onSale: Boolean, reason: String?) =
        database.transaction { connection ->
            val skus = connection.prepareStatement(
                "SELECT id, stock FROM sku WHERE spu_id = ?",
            ).use {
                it.setString(1, productId)
                it.executeQuery().use { rs ->
                    buildList { while (rs.next()) add(rs.getString("id") to rs.getInt("stock")) }
                }
            }
            if (skus.isEmpty()) throw notFound("商品或规格不存在")
            if (!onSale && reason.isNullOrBlank()) {
                throw BusinessException("REASON_REQUIRED", "手动下架必须填写原因")
            }
            skus.forEach { (id, stock) ->
                val state = when {
                    !onSale -> ListingState.MANUAL_OFF
                    stock <= 0 -> ListingState.SOLD_OUT
                    else -> ListingState.ON_SALE
                }
                connection.prepareStatement(
                    """
                    UPDATE sku SET listing_state = ?, off_shelf_reason = ?, updated_at = ?
                    WHERE id = ?
                    """.trimIndent(),
                ).use {
                    it.setString(1, state.name)
                    it.setString(2, if (!onSale) reason.orEmpty().trim() else null)
                    it.setString(3, nowIso())
                    it.setString(4, id)
                    it.executeUpdate()
                }
            }
        }

    fun bulkListing(productIds: List<String>, onSale: Boolean, reason: String?) {
        if (!onSale && reason.isNullOrBlank()) {
            throw BusinessException("REASON_REQUIRED", "手动下架必须填写原因")
        }
        productIds.forEach { setListing(it, onSale, reason) }
    }

    fun archiveProduct(id: String) {
        database.transaction { connection ->
            connection.prepareStatement(
                "UPDATE spu SET archived = 1, updated_at = ? WHERE id = ?",
            ).use {
                it.setString(1, nowIso())
                it.setString(2, id)
                if (it.executeUpdate() == 0) throw notFound("商品不存在")
            }
            connection.prepareStatement(
                "UPDATE sku SET listing_state = 'MANUAL_OFF', off_shelf_reason = '商品已归档', updated_at = ? WHERE spu_id = ?",
            ).use {
                it.setString(1, nowIso())
                it.setString(2, id)
                it.executeUpdate()
            }
        }
    }

    fun addImage(productId: String, relativePath: String): ProductImageDto =
        database.transaction { connection ->
            connection.prepareStatement("SELECT 1 FROM spu WHERE id = ? AND archived = 0").use {
                it.setString(1, productId)
                it.executeQuery().use { rs -> if (!rs.next()) throw notFound("商品不存在") }
            }
            val count = connection.prepareStatement(
                "SELECT COUNT(*) FROM spu_image WHERE spu_id = ?",
            ).use {
                it.setString(1, productId)
                it.executeQuery().use { rs -> rs.next(); rs.getInt(1) }
            }
            if (count >= 5) throw BusinessException("IMAGE_LIMIT", "每个商品最多 5 张图片")
            val id = UUID.randomUUID().toString()
            connection.prepareStatement(
                """
                INSERT INTO spu_image(id, spu_id, relative_path, sort_order, created_at)
                VALUES (?, ?, ?, ?, ?)
                """.trimIndent(),
            ).use {
                it.setString(1, id)
                it.setString(2, productId)
                it.setString(3, relativePath)
                it.setInt(4, count)
                it.setString(5, nowIso())
                it.executeUpdate()
            }
            ProductImageDto(id, "/media/$relativePath", count)
        }

    fun deleteImage(productId: String, imageId: String): String? = database.transaction { connection ->
        val path = connection.prepareStatement(
            "SELECT relative_path FROM spu_image WHERE id = ? AND spu_id = ?",
        ).use {
            it.setString(1, imageId)
            it.setString(2, productId)
            it.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        } ?: throw notFound("图片不存在")
        connection.prepareStatement("DELETE FROM spu_image WHERE id = ?").use {
            it.setString(1, imageId)
            it.executeUpdate()
        }
        path
    }

    fun storeConfig(): StoreConfigDto = database.connection().use { connection ->
        connection.prepareStatement(
            """
            SELECT minimum_order_cents, delivery_fee_cents, payment_qr_path,
                night_start_hour, night_end_hour
            FROM merchant_user LIMIT 1
            """.trimIndent(),
        ).use {
            it.executeQuery().use { rs ->
                if (!rs.next()) StoreConfigDto(5000, 500, null)
                else StoreConfigDto(
                    rs.getLong("minimum_order_cents"),
                    rs.getLong("delivery_fee_cents"),
                    rs.getString("payment_qr_path")?.let { path -> "/media/$path" },
                    rs.getInt("night_start_hour"),
                    rs.getInt("night_end_hour"),
                )
            }
        }
    }

    fun updateStoreConfig(minimumOrderCents: Long, deliveryFeeCents: Long) {
        if (minimumOrderCents !in 0..MAX_STORE_AMOUNT_CENTS ||
            deliveryFeeCents !in 0..MAX_STORE_AMOUNT_CENTS
        ) {
            throw BusinessException("INVALID_AMOUNT", "门店金额超出允许范围")
        }
        database.connection().use { connection ->
            connection.prepareStatement(
                "UPDATE merchant_user SET minimum_order_cents = ?, delivery_fee_cents = ?",
            ).use {
                it.setLong(1, minimumOrderCents)
                it.setLong(2, deliveryFeeCents)
                it.executeUpdate()
            }
        }
    }

    fun setPaymentQr(relativePath: String): String? = database.transaction { connection ->
        val old = connection.prepareStatement("SELECT payment_qr_path FROM merchant_user LIMIT 1").use {
            it.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        }
        connection.prepareStatement("UPDATE merchant_user SET payment_qr_path = ?").use {
            it.setString(1, relativePath)
            it.executeUpdate()
        }
        old
    }

    private fun readProduct(connection: Connection, rs: ResultSet, customerVisibleOnly: Boolean): ProductDto {
        val id = rs.getString("id")
        val images = connection.prepareStatement(
            "SELECT id, relative_path, sort_order FROM spu_image WHERE spu_id = ? ORDER BY sort_order",
        ).use {
            it.setString(1, id)
            it.executeQuery().use { rows ->
                buildList {
                    while (rows.next()) add(
                        ProductImageDto(
                            rows.getString("id"),
                            "/media/${rows.getString("relative_path")}",
                            rows.getInt("sort_order"),
                        ),
                    )
                }
            }
        }
        val condition = if (customerVisibleOnly) {
            "AND (listing_state = 'SOLD_OUT' OR (listing_state = 'ON_SALE' AND stock > 0))"
        } else ""
        val skus = connection.prepareStatement(
            """
            SELECT * FROM sku WHERE spu_id = ? $condition
            ORDER BY weight_kg, variety
            """.trimIndent(),
        ).use {
            it.setString(1, id)
            it.executeQuery().use { rows ->
                buildList {
                    while (rows.next()) add(
                        SkuDto(
                            id = rows.getString("id"),
                            variety = rows.getString("variety"),
                            weightKg = rows.getDouble("weight_kg"),
                            priceCents = rows.getLong("price_cents"),
                            stock = rows.getInt("stock"),
                            listingState = ListingState.valueOf(rows.getString("listing_state")),
                            offShelfReason = rows.getString("off_shelf_reason"),
                        ),
                    )
                }
            }
        }
        return ProductDto(
            id = id,
            name = rs.getString("name"),
            description = rs.getString("description"),
            origin = rs.getString("origin"),
            shelfLife = rs.getString("shelf_life"),
            storage = rs.getString("storage"),
            categoryId = rs.getString("category_id"),
            categoryName = rs.getString("category_name") ?: "未分类",
            archived = rs.boolean("archived"),
            images = images,
            skus = skus,
            lowestPriceCents = skus.minOfOrNull { it.priceCents },
            availableStock = skus.sumOf { it.stock },
        )
    }

    private fun loadProductTx(connection: Connection, id: String): ProductDto {
        connection.prepareStatement(
            """
            SELECT s.*, c.name AS category_name
            FROM spu s LEFT JOIN category c ON c.id = s.category_id WHERE s.id = ?
            """.trimIndent(),
        ).use { statement ->
            statement.setString(1, id)
            statement.executeQuery().use { rs ->
                if (!rs.next()) throw notFound("商品不存在")
                return readProduct(connection, rs, false)
            }
        }
    }

    private fun insertSku(connection: Connection, productId: String, request: SkuUpsertRequest) {
        validateSku(request)
        val state = if (request.stock > 0) ListingState.ON_SALE else ListingState.SOLD_OUT
        connection.prepareStatement(
            """
            INSERT INTO sku(
                id, spu_id, variety, weight_kg, price_cents, stock,
                listing_state, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        ).use {
            it.setString(1, UUID.randomUUID().toString())
            it.setString(2, productId)
            it.setString(3, request.variety.trim())
            it.setDouble(4, request.weightKg)
            it.setLong(5, request.priceCents)
            it.setInt(6, request.stock)
            it.setString(7, state.name)
            it.setString(8, nowIso())
            it.setString(9, nowIso())
            it.executeUpdate()
        }
    }

    private fun updateSku(connection: Connection, request: SkuUpsertRequest) {
        validateSku(request)
        val id = request.id ?: throw BusinessException("INVALID_SKU", "规格 ID 缺失")
        val previous = connection.prepareStatement(
            "SELECT listing_state FROM sku WHERE id = ?",
        ).use {
            it.setString(1, id)
            it.executeQuery().use { rs ->
                if (!rs.next()) throw notFound("规格不存在")
                ListingState.valueOf(rs.getString(1))
            }
        }
        val state = when {
            previous == ListingState.MANUAL_OFF -> ListingState.MANUAL_OFF
            request.stock <= 0 -> ListingState.SOLD_OUT
            else -> ListingState.ON_SALE
        }
        connection.prepareStatement(
            """
            UPDATE sku SET variety = ?, weight_kg = ?, price_cents = ?, stock = ?,
                listing_state = ?, updated_at = ?
            WHERE id = ?
            """.trimIndent(),
        ).use {
            it.setString(1, request.variety.trim())
            it.setDouble(2, request.weightKg)
            it.setLong(3, request.priceCents)
            it.setInt(4, request.stock)
            it.setString(5, state.name)
            it.setString(6, nowIso())
            it.setString(7, id)
            it.executeUpdate()
        }
    }

    private fun validateProduct(request: ProductUpsertRequest) {
        if (request.name.trim().length !in 2..60) {
            throw BusinessException("INVALID_PRODUCT", "商品名称应为 2 至 60 个字")
        }
        if (request.skus.isEmpty()) throw BusinessException("INVALID_PRODUCT", "至少需要一个 SKU")
        val keys = request.skus.map { "${it.variety.trim()}:${it.weightKg}" }
        if (keys.size != keys.toSet().size) {
            throw BusinessException("DUPLICATE_SKU", "同一商品的品种与重量组合不能重复")
        }
    }

    private fun validateCategory(request: CategoryUpsertRequest) {
        if (request.name.trim().length !in 1..20) {
            throw BusinessException("INVALID_CATEGORY", "分类名称应为 1 至 20 个字")
        }
    }

    private fun validateCategoryReference(connection: Connection, categoryId: String?) {
        if (categoryId == null) return
        val exists = connection.prepareStatement(
            "SELECT 1 FROM category WHERE id = ?",
        ).use {
            it.setString(1, categoryId)
            it.executeQuery().use { rs -> rs.next() }
        }
        if (!exists) throw BusinessException("INVALID_CATEGORY", "分类不存在")
    }

    private fun ensureCategoryNameAvailable(
        connection: Connection,
        name: String,
        excludingId: String? = null,
    ) {
        val sql = if (excludingId == null) {
            "SELECT 1 FROM category WHERE name = ?"
        } else {
            "SELECT 1 FROM category WHERE name = ? AND id <> ?"
        }
        val exists = connection.prepareStatement(sql).use {
            it.setString(1, name)
            if (excludingId != null) it.setString(2, excludingId)
            it.executeQuery().use { rs -> rs.next() }
        }
        if (exists) throw BusinessException("DUPLICATE_CATEGORY", "分类名称已存在")
    }

    private fun validateSku(request: SkuUpsertRequest) {
        if (request.variety.isBlank() ||
            request.weightKg !in 0.001..1000.0 ||
            request.priceCents !in 1..MAX_SKU_PRICE_CENTS ||
            request.stock !in 0..MAX_STOCK
        ) {
            throw BusinessException("INVALID_SKU", "请检查规格、重量、价格和库存")
        }
    }

    private companion object {
        const val MAX_SKU_PRICE_CENTS = 10_000_000L
        const val MAX_STORE_AMOUNT_CENTS = 10_000_000L
        const val MAX_STOCK = 1_000_000
    }
}

class AddressRepository(private val database: Database) {
    fun list(customerId: String): List<AddressDto> = database.connection().use { connection ->
        connection.prepareStatement(
            """
            SELECT id, recipient, phone, detail, is_default
            FROM customer_address WHERE customer_id = ?
            ORDER BY is_default DESC, updated_at DESC
            """.trimIndent(),
        ).use {
            it.setString(1, customerId)
            it.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(
                        AddressDto(
                            rs.getString("id"),
                            rs.getString("recipient"),
                            rs.getString("phone"),
                            rs.getString("detail"),
                            rs.boolean("is_default"),
                        ),
                    )
                }
            }
        }
    }

    fun create(customerId: String, request: AddressUpsertRequest): AddressDto =
        database.transaction { connection ->
            validateAddress(request)
            val id = UUID.randomUUID().toString()
            if (request.isDefault) {
                connection.prepareStatement(
                    "UPDATE customer_address SET is_default = 0 WHERE customer_id = ?",
                ).use {
                    it.setString(1, customerId)
                    it.executeUpdate()
                }
            }
            connection.prepareStatement(
                """
                INSERT INTO customer_address(
                    id, customer_id, recipient, phone, detail, is_default, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
            ).use {
                it.setString(1, id)
                it.setString(2, customerId)
                it.setString(3, request.recipient.trim())
                it.setString(4, request.phone.trim())
                it.setString(5, request.detail.trim())
                it.setInt(6, if (request.isDefault) 1 else 0)
                it.setString(7, nowIso())
                it.setString(8, nowIso())
                it.executeUpdate()
            }
            AddressDto(id, request.recipient.trim(), request.phone.trim(), request.detail.trim(), request.isDefault)
        }

    fun update(customerId: String, id: String, request: AddressUpsertRequest): AddressDto =
        database.transaction { connection ->
            validateAddress(request)
            if (request.isDefault) {
                connection.prepareStatement(
                    "UPDATE customer_address SET is_default = 0 WHERE customer_id = ?",
                ).use {
                    it.setString(1, customerId)
                    it.executeUpdate()
                }
            }
            val changed = connection.prepareStatement(
                """
                UPDATE customer_address SET recipient = ?, phone = ?, detail = ?,
                    is_default = ?, updated_at = ?
                WHERE id = ? AND customer_id = ?
                """.trimIndent(),
            ).use {
                it.setString(1, request.recipient.trim())
                it.setString(2, request.phone.trim())
                it.setString(3, request.detail.trim())
                it.setInt(4, if (request.isDefault) 1 else 0)
                it.setString(5, nowIso())
                it.setString(6, id)
                it.setString(7, customerId)
                it.executeUpdate()
            }
            if (changed == 0) throw notFound("地址不存在")
            AddressDto(id, request.recipient.trim(), request.phone.trim(), request.detail.trim(), request.isDefault)
        }

    fun delete(customerId: String, id: String) {
        database.connection().use { connection ->
            connection.prepareStatement(
                "DELETE FROM customer_address WHERE id = ? AND customer_id = ?",
            ).use {
                it.setString(1, id)
                it.setString(2, customerId)
                if (it.executeUpdate() == 0) throw notFound("地址不存在")
            }
        }
    }

    private fun validateAddress(request: AddressUpsertRequest) {
        if (request.recipient.isBlank() || request.phone.isBlank() || request.detail.isBlank()) {
            throw BusinessException("INVALID_ADDRESS", "收货人、电话和详细地址不能为空")
        }
        if (!com.jinghe.rice.shared.model.Validation.phone(request.phone).valid) {
            throw BusinessException("INVALID_ADDRESS", "联系电话应为 11 位手机号")
        }
    }
}
