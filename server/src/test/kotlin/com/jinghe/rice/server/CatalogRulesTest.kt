@file:OptIn(kotlin.io.path.ExperimentalPathApi::class)

package com.jinghe.rice.server

import com.jinghe.rice.shared.model.CategoryUpsertRequest
import com.jinghe.rice.shared.model.ListingState
import com.jinghe.rice.shared.model.ProductUpsertRequest
import com.jinghe.rice.shared.model.SkuUpsertRequest
import java.nio.file.Files
import kotlin.io.path.deleteRecursively
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatalogRulesTest {
    @Test
    fun `manual off remains off after restock while sold out recovers`() {
        withCatalog { catalog ->
            val created = catalog.createProduct(productRequest(stock = 5))
            val sku = created.skus.single()
            catalog.setListing(created.id, false, "主动隐藏")
            assertTrue(catalog.products(customerVisibleOnly = true).none { it.id == created.id })

            val restocked = catalog.updateProduct(
                created.id,
                productRequest(stock = 30).copy(
                    skus = listOf(
                        SkuUpsertRequest(sku.id, "香米", 5.0, 4990, 30),
                    ),
                ),
            )
            assertEquals(ListingState.MANUAL_OFF, restocked.skus.single().listingState)

            catalog.setListing(created.id, true, null)
            val soldOut = catalog.updateProduct(
                created.id,
                productRequest(stock = 0).copy(
                    skus = listOf(
                        SkuUpsertRequest(sku.id, "香米", 5.0, 4990, 0),
                    ),
                ),
            )
            assertEquals(ListingState.SOLD_OUT, soldOut.skus.single().listingState)
            assertTrue(catalog.products(customerVisibleOnly = true).any { it.id == created.id })

            val availableAgain = catalog.updateProduct(
                created.id,
                productRequest(stock = 3).copy(
                    skus = listOf(
                        SkuUpsertRequest(sku.id, "香米", 5.0, 4990, 3),
                    ),
                ),
            )
            assertEquals(ListingState.ON_SALE, availableAgain.skus.single().listingState)
        }
    }

    @Test
    fun `deleting category moves product to uncategorized and archive hides it`() {
        withCatalog { catalog ->
            val category = catalog.createCategory(CategoryUpsertRequest("临时分类", 9))
            val product = catalog.createProduct(
                productRequest(stock = 5).copy(categoryId = category.id),
            )
            catalog.deleteCategory(category.id)
            val uncategorized = catalog.product(product.id, customerVisibleOnly = false)
            assertNull(uncategorized.categoryId)
            assertEquals("未分类", uncategorized.categoryName)

            assertTrue(catalog.products(customerVisibleOnly = true).any { it.id == product.id })
            catalog.archiveProduct(product.id)
            assertTrue(catalog.products(customerVisibleOnly = true).none { it.id == product.id })
            assertTrue(catalog.product(product.id, customerVisibleOnly = false).archived)
        }
    }

    private fun withCatalog(block: (CatalogRepository) -> Unit) {
        val config = AppConfig(
            dataDir = Files.createTempDirectory("jinghe-catalog-test-"),
            port = 0,
            seedDemoData = false,
        )
        val database = Database(config)
        database.initialize()
        try {
            block(CatalogRepository(database))
        } finally {
            config.dataDir.deleteRecursively()
        }
    }

    private fun productRequest(stock: Int): ProductUpsertRequest = ProductUpsertRequest(
        name = "测试香米",
        description = "测试商品",
        origin = "浙江",
        shelfLife = "12 个月",
        storage = "阴凉干燥",
        categoryId = null,
        skus = listOf(SkuUpsertRequest(null, "香米", 5.0, 4990, stock)),
    )
}
