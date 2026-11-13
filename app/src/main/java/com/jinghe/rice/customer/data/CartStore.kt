package com.jinghe.rice.customer.data

import com.jinghe.rice.common.data.SessionStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class CartEntry(
    val skuId: String,
    val productId: String,
    val productName: String,
    val variety: String,
    val weightKg: Double,
    val priceCents: Long,
    val imageUrl: String?,
    val quantity: Int,
)

class CartStore(private val session: SessionStore) {
    private val serializer = ListSerializer(CartEntry.serializer())

    fun load(): List<CartEntry> = session.loadCart()?.let {
        runCatching { Json.decodeFromString(serializer, it) }.getOrNull()
    }.orEmpty()

    fun save(entries: List<CartEntry>) {
        session.saveCart(Json.encodeToString(serializer, entries))
    }
}
