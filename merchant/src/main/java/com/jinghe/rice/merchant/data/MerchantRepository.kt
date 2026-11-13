package com.jinghe.rice.merchant.data

import com.jinghe.rice.common.data.SessionStore
import com.jinghe.rice.common.network.ApiClient
import com.jinghe.rice.shared.model.ActionResponse
import com.jinghe.rice.shared.model.AuthResponse
import com.jinghe.rice.shared.model.BackupStatusDto
import com.jinghe.rice.shared.model.BootstrapStatus
import com.jinghe.rice.shared.model.BulkListingRequest
import com.jinghe.rice.shared.model.CancelByCustomerRequest
import com.jinghe.rice.shared.model.CancelDecisionRequest
import com.jinghe.rice.shared.model.CategoryDto
import com.jinghe.rice.shared.model.CategoryUpsertRequest
import com.jinghe.rice.shared.model.ChangePasswordRequest
import com.jinghe.rice.shared.model.ListingChangeRequest
import com.jinghe.rice.shared.model.MerchantLoginRequest
import com.jinghe.rice.shared.model.MerchantSetupRequest
import com.jinghe.rice.shared.model.OrderDto
import com.jinghe.rice.shared.model.OrderStatus
import com.jinghe.rice.shared.model.ProductDto
import com.jinghe.rice.shared.model.ProductImageDto
import com.jinghe.rice.shared.model.ProductUpsertRequest
import com.jinghe.rice.shared.model.RefundRequest
import com.jinghe.rice.shared.model.StatisticsDto
import com.jinghe.rice.shared.model.StoreConfigDto
import com.jinghe.rice.shared.model.StoreConfigUpdateRequest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

class MerchantRepository(private val session: SessionStore) {
    val api = ApiClient(session.apiBaseUrl) { session.token }

    suspend fun bootstrap(): BootstrapStatus =
        api.get("/api/bootstrap", BootstrapStatus.serializer())

    suspend fun setup(password: String): AuthResponse = api.post(
        "/api/setup/merchant",
        MerchantSetupRequest(password),
        MerchantSetupRequest.serializer(),
        AuthResponse.serializer(),
    )

    suspend fun login(password: String): AuthResponse = api.post(
        "/api/auth/merchant",
        MerchantLoginRequest("boss", password),
        MerchantLoginRequest.serializer(),
        AuthResponse.serializer(),
    )

    suspend fun categories(): List<CategoryDto> =
        api.get("/api/merchant/categories", ListSerializer(CategoryDto.serializer()))

    suspend fun createCategory(name: String): CategoryDto = api.post(
        "/api/merchant/categories",
        CategoryUpsertRequest(name, 0),
        CategoryUpsertRequest.serializer(),
        CategoryDto.serializer(),
    )

    suspend fun updateCategory(id: String, name: String): CategoryDto = api.put(
        "/api/merchant/categories/$id",
        CategoryUpsertRequest(name, 0),
        CategoryUpsertRequest.serializer(),
        CategoryDto.serializer(),
    )

    suspend fun deleteCategory(id: String): ActionResponse =
        api.delete("/api/merchant/categories/$id", ActionResponse.serializer())

    suspend fun products(): List<ProductDto> =
        api.get("/api/merchant/products", ListSerializer(ProductDto.serializer()))

    suspend fun createProduct(request: ProductUpsertRequest): ProductDto = api.post(
        "/api/merchant/products",
        request,
        ProductUpsertRequest.serializer(),
        ProductDto.serializer(),
    )

    suspend fun updateProduct(id: String, request: ProductUpsertRequest): ProductDto = api.put(
        "/api/merchant/products/$id",
        request,
        ProductUpsertRequest.serializer(),
        ProductDto.serializer(),
    )

    suspend fun archiveProduct(id: String): ActionResponse =
        api.delete("/api/merchant/products/$id", ActionResponse.serializer())

    suspend fun setListing(id: String, onSale: Boolean, reason: String?): ActionResponse {
        val path = if (onSale) "/api/merchant/products/$id/on-shelf" else "/api/merchant/products/$id/off-shelf"
        return if (onSale) api.postEmpty(path, ActionResponse.serializer())
        else api.post(
            path,
            ListingChangeRequest(reason.orEmpty()),
            ListingChangeRequest.serializer(),
            ActionResponse.serializer(),
        )
    }

    suspend fun bulkListing(ids: List<String>, onSale: Boolean, reason: String?): ActionResponse = api.post(
        "/api/merchant/products/bulk-listing",
        BulkListingRequest(ids, onSale, reason),
        BulkListingRequest.serializer(),
        ActionResponse.serializer(),
    )

    suspend fun uploadProductImage(id: String, name: String, type: String, bytes: ByteArray): ProductImageDto {
        val raw = api.uploadImage("/api/merchant/products/$id/images", name, type, bytes)
        return Json.decodeFromString(ProductImageDto.serializer(), raw)
    }

    suspend fun deleteProductImage(productId: String, imageId: String): ActionResponse =
        api.delete("/api/merchant/products/$productId/images/$imageId", ActionResponse.serializer())

    suspend fun orders(status: OrderStatus? = null, abnormalOnly: Boolean = false): List<OrderDto> {
        val query = buildList {
            status?.let { add("status=${it.name}") }
            if (abnormalOnly) add("abnormal=true")
        }.joinToString("&")
        val suffix = if (query.isBlank()) "" else "?$query"
        return api.get("/api/merchant/orders$suffix", ListSerializer(OrderDto.serializer()))
    }

    suspend fun accept(id: String): OrderDto =
        api.postEmpty("/api/merchant/orders/$id/accept", OrderDto.serializer())

    suspend fun reject(id: String, reason: String): OrderDto = api.post(
        "/api/merchant/orders/$id/reject",
        CancelByCustomerRequest(reason),
        CancelByCustomerRequest.serializer(),
        OrderDto.serializer(),
    )

    suspend fun cancel(id: String): OrderDto =
        api.postEmpty("/api/merchant/orders/$id/cancel", OrderDto.serializer())

    suspend fun decideCancel(id: String, approved: Boolean, note: String): OrderDto = api.post(
        "/api/merchant/orders/$id/cancel-decision",
        CancelDecisionRequest(approved, note),
        CancelDecisionRequest.serializer(),
        OrderDto.serializer(),
    )

    suspend fun confirmPayment(id: String): OrderDto =
        api.postEmpty("/api/merchant/orders/$id/confirm-payment", OrderDto.serializer())

    suspend fun refund(id: String, amountCents: Long, reason: String): OrderDto = api.post(
        "/api/merchant/orders/$id/refund",
        RefundRequest(amountCents, reason),
        RefundRequest.serializer(),
        OrderDto.serializer(),
    )

    suspend fun statistics(range: String): StatisticsDto =
        api.get("/api/merchant/statistics?range=$range", StatisticsDto.serializer())

    suspend fun storeConfig(): StoreConfigDto =
        api.get("/api/merchant/store-config", StoreConfigDto.serializer())

    suspend fun updateStoreConfig(minimum: Long, fee: Long): StoreConfigDto = api.put(
        "/api/merchant/store-config",
        StoreConfigUpdateRequest(minimum, fee),
        StoreConfigUpdateRequest.serializer(),
        StoreConfigDto.serializer(),
    )

    suspend fun uploadPaymentQr(name: String, type: String, bytes: ByteArray): StoreConfigDto {
        val raw = api.uploadImage("/api/merchant/payment-qr", name, type, bytes)
        return Json.decodeFromString(StoreConfigDto.serializer(), raw)
    }

    suspend fun changePassword(current: String, new: String): ActionResponse = api.post(
        "/api/merchant/password",
        ChangePasswordRequest(current, new),
        ChangePasswordRequest.serializer(),
        ActionResponse.serializer(),
    )

    suspend fun latestBackup(): BackupStatusDto =
        api.get("/api/merchant/backups/latest", BackupStatusDto.serializer())

    suspend fun createBackup(): BackupStatusDto =
        api.postEmpty("/api/merchant/backups", BackupStatusDto.serializer())

    suspend fun logout(): ActionResponse =
        api.postEmpty("/api/logout", ActionResponse.serializer())
}
