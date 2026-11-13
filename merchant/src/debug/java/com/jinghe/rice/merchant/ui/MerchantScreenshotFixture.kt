package com.jinghe.rice.merchant.ui

import androidx.compose.runtime.Composable
import com.jinghe.rice.shared.model.OrderDto
import com.jinghe.rice.shared.model.OrderItemDto
import com.jinghe.rice.shared.model.OrderStatus
import com.jinghe.rice.shared.model.StatisticsDto
import java.time.Instant

@Composable
internal fun MerchantDashboardScreenshot() {
    val dateTime = Instant.now().toString()
    val order = OrderDto(
        id = "order-preview",
        orderNo = "JH202611131530A001",
        customerName = "陈女士",
        status = OrderStatus.PENDING_ACCEPT,
        itemsSubtotalCents = 14180,
        deliveryFeeCents = 500,
        totalCents = 14680,
        recipient = "陈女士",
        phone = "138****8000",
        address = "杭州市西湖区",
        expectedDeliveryTime = "明天下午前",
        items = listOf(
            OrderItemDto("东北珍珠香米", "珍珠香米", 5.0, 4990, 1, 4990),
            OrderItemDto("东北珍珠香米", "珍珠香米", 10.0, 9490, 1, 9490),
        ),
        createdAt = dateTime,
    )
    DashboardScreen(
        orders = listOf(order),
        products = emptyList(),
        stats = StatisticsDto(
            from = dateTime,
            to = dateTime,
            completedOrderCount = 8,
            productSalesCents = 69800,
            refundCents = 1000,
        ),
        range = "TODAY",
        onRange = {},
        onOrder = {},
        onGoOrders = {},
        onGoProducts = {},
    )
}
