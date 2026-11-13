package com.jinghe.rice.customer.ui

import androidx.compose.runtime.Composable
import com.jinghe.rice.shared.model.CategoryDto
import com.jinghe.rice.shared.model.ListingState
import com.jinghe.rice.shared.model.ProductDto
import com.jinghe.rice.shared.model.SkuDto
import com.jinghe.rice.shared.model.StoreConfigDto

@Composable
internal fun CustomerHomeScreenshot() {
    val first = ProductDto(
        id = "spu-rice",
        name = "东北珍珠香米",
        description = "新米清香，米粒圆润，适合日常焖饭。",
        origin = "黑龙江五常",
        shelfLife = "12 个月",
        storage = "阴凉干燥处密封保存",
        categoryId = "cat-rice",
        categoryName = "稻米",
        archived = false,
        skus = listOf(
            SkuDto("sku-5", "珍珠香米", 5.0, 4990, 36, ListingState.ON_SALE),
            SkuDto("sku-10", "珍珠香米", 10.0, 9490, 22, ListingState.ON_SALE),
        ),
        lowestPriceCents = 4990,
        availableStock = 58,
    )
    val second = first.copy(
        id = "spu-grain",
        name = "五色杂粮组合",
        description = "一袋多样，煮粥焖饭都合适。",
        categoryId = "cat-grain",
        categoryName = "杂粮",
        skus = listOf(SkuDto("sku-grain", "五色杂粮", 2.5, 3590, 0, ListingState.SOLD_OUT)),
        lowestPriceCents = 3590,
        availableStock = 0,
    )
    HomeScreen(
        categories = listOf(CategoryDto("cat-rice", "稻米"), CategoryDto("cat-grain", "杂粮")),
        products = listOf(first, second),
        storeConfig = StoreConfigDto(5000, 500),
        onProductClick = {},
        onRetry = {},
    )
}
