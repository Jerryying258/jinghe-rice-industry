package com.jinghe.rice.customer.data

import com.jinghe.rice.common.data.SessionStore
import com.jinghe.rice.common.network.ApiClient
import com.jinghe.rice.shared.model.ActionResponse
import com.jinghe.rice.shared.model.AddressDto
import com.jinghe.rice.shared.model.AddressUpsertRequest
import com.jinghe.rice.shared.model.AuthResponse
import com.jinghe.rice.shared.model.CancelByCustomerRequest
import com.jinghe.rice.shared.model.CategoryDto
import com.jinghe.rice.shared.model.CreateOrderRequest
import com.jinghe.rice.shared.model.CustomerLoginRequest
import com.jinghe.rice.shared.model.OrderDto
import com.jinghe.rice.shared.model.ProductDto
import com.jinghe.rice.shared.model.StoreConfigDto
import com.jinghe.rice.shared.model.UpdateDeliveryRequest
import kotlinx.serialization.builtins.ListSerializer

class CustomerRepository(private val session: SessionStore) {
    val api = ApiClient(session.apiBaseUrl) { session.token }

    suspend fun login(name: String, phone: String): AuthResponse = api.post(
        "/api/auth/customer",
        CustomerLoginRequest(name, phone),
        CustomerLoginRequest.serializer(),
        AuthResponse.serializer(),
    )

    suspend fun categories(): List<CategoryDto> =
        api.get("/api/customer/categories", ListSerializer(CategoryDto.serializer()))

    suspend fun products(): List<ProductDto> =
        api.get("/api/customer/products", ListSerializer(ProductDto.serializer()))

    suspend fun storeConfig(): StoreConfigDto =
        api.get("/api/customer/store-config", StoreConfigDto.serializer())

    suspend fun addresses(): List<AddressDto> =
        api.get("/api/customer/addresses", ListSerializer(AddressDto.serializer()))

    suspend fun createAddress(request: AddressUpsertRequest): AddressDto = api.post(
        "/api/customer/addresses",
        request,
        AddressUpsertRequest.serializer(),
        AddressDto.serializer(),
    )

    suspend fun updateAddress(id: String, request: AddressUpsertRequest): AddressDto = api.put(
        "/api/customer/addresses/$id",
        request,
        AddressUpsertRequest.serializer(),
        AddressDto.serializer(),
    )

    suspend fun deleteAddress(id: String): ActionResponse =
        api.delete("/api/customer/addresses/$id", ActionResponse.serializer())

    suspend fun orders(): List<OrderDto> =
        api.get("/api/customer/orders", ListSerializer(OrderDto.serializer()))

    suspend fun order(id: String): OrderDto =
        api.get("/api/customer/orders/$id", OrderDto.serializer())

    suspend fun createOrder(request: CreateOrderRequest): OrderDto = api.post(
        "/api/customer/orders",
        request,
        CreateOrderRequest.serializer(),
        OrderDto.serializer(),
    )

    suspend fun updateDelivery(id: String, request: UpdateDeliveryRequest): OrderDto = api.patch(
        "/api/customer/orders/$id/delivery",
        request,
        UpdateDeliveryRequest.serializer(),
        OrderDto.serializer(),
    )

    suspend fun cancel(id: String, reason: String): OrderDto = api.post(
        "/api/customer/orders/$id/cancel",
        CancelByCustomerRequest(reason),
        CancelByCustomerRequest.serializer(),
        OrderDto.serializer(),
    )

    suspend fun requestCancel(id: String, reason: String): OrderDto = api.post(
        "/api/customer/orders/$id/cancel-request",
        CancelByCustomerRequest(reason),
        CancelByCustomerRequest.serializer(),
        OrderDto.serializer(),
    )

    suspend fun declarePayment(id: String): OrderDto =
        api.postEmpty("/api/customer/orders/$id/declare-payment", OrderDto.serializer())

    suspend fun logout(): ActionResponse =
        api.postEmpty("/api/logout", ActionResponse.serializer())

    suspend fun deleteAccount(): ActionResponse =
        api.delete("/api/customer/account", ActionResponse.serializer())
}
