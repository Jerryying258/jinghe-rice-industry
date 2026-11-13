package com.jinghe.rice.shared.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class UserRole {
    @SerialName("CUSTOMER") CUSTOMER,
    @SerialName("MERCHANT") MERCHANT,
}

@Serializable
enum class OrderStatus {
    @SerialName("PENDING_ACCEPT") PENDING_ACCEPT,
    @SerialName("PENDING_PAYMENT") PENDING_PAYMENT,
    @SerialName("PENDING_CONFIRM") PENDING_CONFIRM,
    @SerialName("COMPLETED") COMPLETED,
    @SerialName("CANCELLED") CANCELLED,
}

@Serializable
enum class ListingState {
    @SerialName("ON_SALE") ON_SALE,
    @SerialName("MANUAL_OFF") MANUAL_OFF,
    @SerialName("SOLD_OUT") SOLD_OUT,
}

@Serializable
enum class CancelRequestStatus {
    @SerialName("PENDING") PENDING,
    @SerialName("APPROVED") APPROVED,
    @SerialName("REJECTED") REJECTED,
}

@Serializable
data class CustomerProfile(
    val id: String,
    val name: String,
    val phone: String,
)

@Serializable
data class MerchantProfile(
    val id: String,
    val username: String,
)

@Serializable
data class AuthResponse(
    val token: String,
    val role: UserRole,
    val customer: CustomerProfile? = null,
    val merchant: MerchantProfile? = null,
)

@Serializable
data class CustomerLoginRequest(
    val name: String,
    val phone: String,
)

@Serializable
data class MerchantLoginRequest(
    val username: String,
    val password: String,
)

@Serializable
data class MerchantSetupRequest(
    val password: String,
)

@Serializable
data class ChangePasswordRequest(
    val currentPassword: String,
    val newPassword: String,
)

@Serializable
data class BootstrapStatus(
    val merchantConfigured: Boolean,
)

@Serializable
data class CategoryDto(
    val id: String,
    val name: String,
    val sortOrder: Int = 0,
)

@Serializable
data class CategoryUpsertRequest(
    val name: String,
    val sortOrder: Int = 0,
)

@Serializable
data class SkuDto(
    val id: String,
    val variety: String,
    val weightKg: Double,
    val priceCents: Long,
    val stock: Int,
    val listingState: ListingState,
    val offShelfReason: String? = null,
)

@Serializable
data class SkuUpsertRequest(
    val id: String? = null,
    val variety: String,
    val weightKg: Double,
    val priceCents: Long,
    val stock: Int,
)

@Serializable
data class ProductImageDto(
    val id: String,
    val url: String,
    val sortOrder: Int,
)

@Serializable
data class ProductDto(
    val id: String,
    val name: String,
    val description: String,
    val origin: String,
    val shelfLife: String,
    val storage: String,
    val categoryId: String? = null,
    val categoryName: String = "未分类",
    val archived: Boolean,
    val images: List<ProductImageDto> = emptyList(),
    val skus: List<SkuDto> = emptyList(),
    val lowestPriceCents: Long? = null,
    val availableStock: Int = 0,
)

@Serializable
data class ProductUpsertRequest(
    val name: String,
    val description: String,
    val origin: String,
    val shelfLife: String,
    val storage: String,
    val categoryId: String? = null,
    val skus: List<SkuUpsertRequest>,
)

@Serializable
data class ListingChangeRequest(
    val reason: String,
)

@Serializable
data class BulkListingRequest(
    val productIds: List<String>,
    val onSale: Boolean,
    val reason: String? = null,
)

@Serializable
data class AddressDto(
    val id: String,
    val recipient: String,
    val phone: String,
    val detail: String,
    val isDefault: Boolean,
)

@Serializable
data class AddressUpsertRequest(
    val recipient: String,
    val phone: String,
    val detail: String,
    val isDefault: Boolean = false,
)

@Serializable
data class CartLineRequest(
    val skuId: String,
    val quantity: Int,
)

@Serializable
data class CreateOrderRequest(
    val clientOrderId: String,
    val items: List<CartLineRequest>,
    val recipient: String,
    val phone: String,
    val address: String,
    val expectedDeliveryTime: String,
    val saveAddress: Boolean = false,
)

@Serializable
data class UpdateDeliveryRequest(
    val recipient: String,
    val phone: String,
    val address: String,
    val expectedDeliveryTime: String,
)

@Serializable
data class CancelByCustomerRequest(
    val reason: String,
)

@Serializable
data class CancelDecisionRequest(
    val approved: Boolean,
    val merchantNote: String = "",
)

@Serializable
data class RefundRequest(
    val amountCents: Long,
    val reason: String,
)

@Serializable
data class OrderItemDto(
    val spuName: String,
    val skuVariety: String,
    val weightKg: Double,
    val unitPriceCents: Long,
    val quantity: Int,
    val subtotalCents: Long,
)

@Serializable
data class CancelRequestDto(
    val reason: String,
    val status: CancelRequestStatus,
    val merchantNote: String,
    val createdAt: String,
)

@Serializable
data class RefundDto(
    val amountCents: Long,
    val reason: String,
    val createdAt: String,
)

@Serializable
data class OrderEventDto(
    val type: String,
    val description: String,
    val createdAt: String,
)

@Serializable
data class OrderDto(
    val id: String,
    val orderNo: String,
    val customerName: String,
    val status: OrderStatus,
    val itemsSubtotalCents: Long,
    val deliveryFeeCents: Long,
    val totalCents: Long,
    val actualPaidCents: Long? = null,
    val recipient: String,
    val phone: String,
    val address: String,
    val expectedDeliveryTime: String,
    val items: List<OrderItemDto>,
    val createdAt: String,
    val acceptedAt: String? = null,
    val paymentDeclaredAt: String? = null,
    val confirmedAt: String? = null,
    val cancelledAt: String? = null,
    val cancelReason: String? = null,
    val abnormal: Boolean = false,
    val refunded: Boolean = false,
    val refund: RefundDto? = null,
    val cancelRequest: CancelRequestDto? = null,
    val paymentReminderDue: Boolean = false,
    val events: List<OrderEventDto> = emptyList(),
)

@Serializable
data class StoreConfigDto(
    val minimumOrderCents: Long,
    val deliveryFeeCents: Long,
    val paymentQrUrl: String? = null,
    val nightSilentStartHour: Int = 22,
    val nightSilentEndHour: Int = 6,
)

@Serializable
data class StoreConfigUpdateRequest(
    val minimumOrderCents: Long,
    val deliveryFeeCents: Long,
)

@Serializable
data class StatisticsDto(
    val from: String,
    val to: String,
    val completedOrderCount: Int,
    val productSalesCents: Long,
    val refundCents: Long,
)

@Serializable
data class ApiError(
    val code: String,
    val message: String,
)

@Serializable
data class ActionResponse(
    val ok: Boolean = true,
    val message: String = "",
)

@Serializable
data class BackupStatusDto(
    val databaseIncluded: Boolean,
    val imagesIncluded: Boolean,
    val paymentQrIncluded: Boolean,
    val createdAt: String,
    val fileName: String,
)
