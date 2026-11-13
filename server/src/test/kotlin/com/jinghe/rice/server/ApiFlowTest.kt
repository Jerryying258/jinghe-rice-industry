@file:OptIn(
    kotlin.io.path.ExperimentalPathApi::class,
    kotlinx.serialization.ExperimentalSerializationApi::class,
)

package com.jinghe.rice.server

import com.jinghe.rice.shared.model.AuthResponse
import com.jinghe.rice.shared.model.CancelByCustomerRequest
import com.jinghe.rice.shared.model.CancelDecisionRequest
import com.jinghe.rice.shared.model.CartLineRequest
import com.jinghe.rice.shared.model.ChangePasswordRequest
import com.jinghe.rice.shared.model.CreateOrderRequest
import com.jinghe.rice.shared.model.CustomerLoginRequest
import com.jinghe.rice.shared.model.ListingChangeRequest
import com.jinghe.rice.shared.model.MerchantLoginRequest
import com.jinghe.rice.shared.model.MerchantSetupRequest
import com.jinghe.rice.shared.model.OrderDto
import com.jinghe.rice.shared.model.OrderStatus
import com.jinghe.rice.shared.model.ProductDto
import com.jinghe.rice.shared.model.ProductUpsertRequest
import com.jinghe.rice.shared.model.RefundRequest
import com.jinghe.rice.shared.model.SkuUpsertRequest
import com.jinghe.rice.shared.model.StatisticsDto
import com.jinghe.rice.shared.model.StoreConfigUpdateRequest
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.io.path.deleteRecursively
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApiFlowTest {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    @Test
    fun `complete payment refund and statistics flow`() = withTestServer { client, database ->
        val merchant = createMerchant(client)
        val customer = loginCustomer(client)
        val product = products(client, customer).first { it.skus.size >= 2 }
        val lineOne = product.skus[0]
        val lineTwo = product.skus.getOrElse(1) { product.skus[0] }
        val quantityTwo = if (lineOne.id == lineTwo.id) 1 else 1
        val stockBefore = products(client, merchant)
            .first { it.id == product.id }.skus.associate { it.id to it.stock }
        val request = orderRequest(
            lineOne.id to 1,
            lineTwo.id to quantityTwo,
        )
        val created = createOrder(client, customer, request)
        assertEquals(OrderStatus.PENDING_ACCEPT, created.status)
        val stockAfterSubmit = products(client, merchant)
            .first { it.id == product.id }.skus.associate { it.id to it.stock }
        assertEquals(stockBefore, stockAfterSubmit)

        val accepted = postOrder(
            client,
            "/api/merchant/orders/${created.id}/accept",
            merchant.token,
        )
        assertEquals(OrderStatus.PENDING_PAYMENT, accepted.status)
        val stockAfterAccept = products(client, merchant)
            .first { it.id == product.id }.skus.associate { it.id to it.stock }
        assertEquals(stockBefore.getValue(lineOne.id) - 1, stockAfterAccept.getValue(lineOne.id))
        assertEquals(stockBefore.getValue(lineTwo.id) - quantityTwo, stockAfterAccept.getValue(lineTwo.id))

        val declared = postOrder(
            client,
            "/api/customer/orders/${created.id}/declare-payment",
            customer.token,
        )
        assertEquals(OrderStatus.PENDING_CONFIRM, declared.status)

        val completed = postOrder(
            client,
            "/api/merchant/orders/${created.id}/confirm-payment",
            merchant.token,
        )
        assertEquals(OrderStatus.COMPLETED, completed.status)

        val refund = client.post("/api/merchant/orders/${created.id}/refund") {
            header(HttpHeaders.Authorization, "Bearer ${merchant.token}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(RefundRequest.serializer(), RefundRequest(100, "少送一袋")))
        }
        assertEquals(HttpStatusCode.OK, refund.status)
        val refunded = json.decodeFromString(OrderDto.serializer(), refund.bodyAsText())
        assertEquals(OrderStatus.COMPLETED, refunded.status)
        assertTrue(refunded.refunded)
        assertEquals(100, refunded.refund?.amountCents)
        database.connection().use { connection ->
            connection.prepareStatement(
                "SELECT operator_id FROM refund_record WHERE order_id = ?",
            ).use {
                it.setString(1, created.id)
                it.executeQuery().use { rs ->
                    assertTrue(rs.next())
                    assertEquals(merchant.merchant?.id, rs.getString(1))
                }
            }
        }
        val stockAfterRefund = products(client, merchant)
            .first { it.id == product.id }.skus.associate { it.id to it.stock }
        assertEquals(stockAfterAccept, stockAfterRefund)

        val stats = json.decodeFromString(
            StatisticsDto.serializer(),
            client.getText("/api/merchant/statistics?range=TODAY", merchant.token),
        )
        assertEquals(1, stats.completedOrderCount)
        assertEquals(created.itemsSubtotalCents, stats.productSalesCents)
        assertEquals(100, stats.refundCents)

        val duplicateRefund = client.post("/api/merchant/orders/${created.id}/refund") {
            header(HttpHeaders.Authorization, "Bearer ${merchant.token}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(RefundRequest.serializer(), RefundRequest(50, "重复退款")))
        }
        assertEquals(HttpStatusCode.Conflict, duplicateRefund.status)
    }

    @Test
    fun `cancel request approval releases inventory`() = withTestServer { client, _ ->
        val merchant = createMerchant(client)
        val customer = loginCustomer(client)
        val product = products(client, customer).first { it.skus.size >= 2 }
        val firstSku = product.skus[0]
        val secondSku = product.skus[1]
        val before = firstSku.stock
        val order = createOrder(
            client,
            customer,
            orderRequest(firstSku.id to 1, secondSku.id to 1),
        )
        postOrder(client, "/api/merchant/orders/${order.id}/accept", merchant.token)

        val stockAfterAccept = products(client, merchant)
            .first { it.id == product.id }.skus.first { it.id == firstSku.id }.stock
        assertEquals(before - 1, stockAfterAccept)

        val requestResponse = client.post("/api/customer/orders/${order.id}/cancel-request") {
            header(HttpHeaders.Authorization, "Bearer ${customer.token}")
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    CancelByCustomerRequest.serializer(),
                    CancelByCustomerRequest("临时有事"),
                ),
            )
        }
        assertEquals(HttpStatusCode.OK, requestResponse.status)

        val decision = client.post("/api/merchant/orders/${order.id}/cancel-decision") {
            header(HttpHeaders.Authorization, "Bearer ${merchant.token}")
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    CancelDecisionRequest.serializer(),
                    CancelDecisionRequest(true, "已同意"),
                ),
            )
        }
        assertEquals(HttpStatusCode.OK, decision.status)
        val cancelled = json.decodeFromString(OrderDto.serializer(), decision.bodyAsText())
        assertEquals(OrderStatus.CANCELLED, cancelled.status)

        val stockAfterRelease = products(client, merchant)
            .first { it.id == product.id }.skus.first { it.id == firstSku.id }.stock
        assertEquals(before, stockAfterRelease)
    }

    @Test
    fun `pre-accept cancellation leaves stock and merchant cancellation restores it`() =
        withTestServer { client, _ ->
            val merchant = createMerchant(client)
            val customer = loginCustomer(client)
            val product = products(client, customer).first { it.skus.size >= 2 }
            val firstSku = product.skus[0]
            val secondSku = product.skus[1]
            val before = firstSku.stock

            val directCancel = createOrder(
                client,
                customer,
                orderRequest(firstSku.id to 1, secondSku.id to 1),
            )
            client.post("/api/customer/orders/${directCancel.id}/cancel") {
                header(HttpHeaders.Authorization, "Bearer ${customer.token}")
                contentType(ContentType.Application.Json)
                setBody(
                    json.encodeToString(
                        CancelByCustomerRequest.serializer(),
                        CancelByCustomerRequest("提交错了"),
                    ),
                )
            }
            val afterDirectCancel = products(client, merchant)
                .first { it.id == product.id }.skus.first { it.id == firstSku.id }.stock
            assertEquals(before, afterDirectCancel)

            val merchantCancel = createOrder(
                client,
                customer,
                orderRequest(firstSku.id to 1, secondSku.id to 1),
            )
            postOrder(client, "/api/merchant/orders/${merchantCancel.id}/accept", merchant.token)
            val afterAccept = products(client, merchant)
                .first { it.id == product.id }.skus.first { it.id == firstSku.id }.stock
            assertEquals(before - 1, afterAccept)
            postOrder(client, "/api/merchant/orders/${merchantCancel.id}/cancel", merchant.token)
            val afterMerchantCancel = products(client, merchant)
                .first { it.id == product.id }.skus.first { it.id == firstSku.id }.stock
            assertEquals(before, afterMerchantCancel)
        }

    @Test
    fun `existing order can be accepted after merchant manually hides product`() =
        withTestServer { client, _ ->
            val merchant = createMerchant(client)
            val customer = loginCustomer(client)
            val product = products(client, customer).first { it.skus.size >= 2 }
            val firstSku = product.skus[0]
            val secondSku = product.skus[1]
            val before = firstSku.stock
            val order = createOrder(
                client,
                customer,
                orderRequest(firstSku.id to 1, secondSku.id to 1),
            )
            val hide = client.post("/api/merchant/products/${product.id}/off-shelf") {
                header(HttpHeaders.Authorization, "Bearer ${merchant.token}")
                contentType(ContentType.Application.Json)
                setBody(
                    json.encodeToString(
                        ListingChangeRequest.serializer(),
                        ListingChangeRequest("暂停展示"),
                    ),
                )
            }
            assertEquals(HttpStatusCode.OK, hide.status)

            val accepted = postOrder(client, "/api/merchant/orders/${order.id}/accept", merchant.token)
            assertEquals(OrderStatus.PENDING_PAYMENT, accepted.status)
            val managed = products(client, merchant)
                .first { it.id == product.id }.skus.first { it.id == firstSku.id }
            assertEquals(before - 1, managed.stock)
            assertEquals(com.jinghe.rice.shared.model.ListingState.MANUAL_OFF, managed.listingState)

            client.post("/api/customer/orders/${order.id}/cancel-request") {
                header(HttpHeaders.Authorization, "Bearer ${customer.token}")
                contentType(ContentType.Application.Json)
                setBody(
                    json.encodeToString(
                        CancelByCustomerRequest.serializer(),
                        CancelByCustomerRequest("不再需要"),
                    ),
                )
            }
            client.post("/api/merchant/orders/${order.id}/cancel-decision") {
                header(HttpHeaders.Authorization, "Bearer ${merchant.token}")
                contentType(ContentType.Application.Json)
                setBody(
                    json.encodeToString(
                        CancelDecisionRequest.serializer(),
                        CancelDecisionRequest(true, "同意"),
                    ),
                )
            }
            val released = products(client, merchant)
                .first { it.id == product.id }.skus.first { it.id == firstSku.id }
            assertEquals(before, released.stock)
            assertEquals(com.jinghe.rice.shared.model.ListingState.MANUAL_OFF, released.listingState)
        }

    @Test
    fun `order snapshots survive product edits and archive`() = withTestServer { client, _ ->
        val merchant = createMerchant(client)
        val customer = loginCustomer(client)
        val product = products(client, customer).first { it.skus.size >= 2 }
        val order = createOrder(
            client,
            customer,
            orderRequest(product.skus[0].id to 1, product.skus[1].id to 1),
        )
        val originalName = order.items.first().spuName
        val originalPrice = order.items.first().unitPriceCents
        val updatedRequest = ProductUpsertRequest(
            name = "改名后的商品",
            description = "新描述",
            origin = product.origin,
            shelfLife = product.shelfLife,
            storage = product.storage,
            categoryId = product.categoryId,
            skus = product.skus.map {
                SkuUpsertRequest(it.id, it.variety, it.weightKg, it.priceCents + 100, it.stock)
            },
        )
        val update = client.put("/api/merchant/products/${product.id}") {
            header(HttpHeaders.Authorization, "Bearer ${merchant.token}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(ProductUpsertRequest.serializer(), updatedRequest))
        }
        assertEquals(HttpStatusCode.OK, update.status)
        val archive = client.delete("/api/merchant/products/${product.id}") {
            header(HttpHeaders.Authorization, "Bearer ${merchant.token}")
        }
        assertEquals(HttpStatusCode.OK, archive.status)
        assertTrue(products(client, customer).none { it.id == product.id })

        val historical = json.decodeFromString(
            OrderDto.serializer(),
            client.getText("/api/customer/orders/${order.id}", customer.token),
        )
        assertEquals(originalName, historical.items.first().spuName)
        assertEquals(originalPrice, historical.items.first().unitPriceCents)
    }

    @Test
    fun `accept rolls back every inventory line when one sku is insufficient`() =
        withTestServer { client, database ->
            val merchant = createMerchant(client)
            val customer = loginCustomer(client)
            val product = products(client, customer).first { it.skus.size >= 2 }
            val first = product.skus[0]
            val second = product.skus[1]
            val order = createOrder(
                client,
                customer,
                orderRequest(first.id to 1, second.id to 1),
            )
            database.connection().use { connection ->
                connection.prepareStatement("UPDATE sku SET stock = 0 WHERE id = ?").use {
                    it.setString(1, second.id)
                    it.executeUpdate()
                }
            }
            val response = client.post("/api/merchant/orders/${order.id}/accept") {
                header(HttpHeaders.Authorization, "Bearer ${merchant.token}")
            }
            assertEquals(HttpStatusCode.Conflict, response.status)

            val after = products(client, merchant)
                .first { it.id == product.id }.skus.first { it.id == first.id }.stock
            assertEquals(first.stock, after)
            val unchanged = json.decodeFromString(
                OrderDto.serializer(),
                client.getText("/api/merchant/orders/${order.id}", merchant.token),
            )
            assertEquals(OrderStatus.PENDING_ACCEPT, unchanged.status)
        }

    @Test
    fun `client order id is idempotent`() = withTestServer { client, _ ->
        val merchant = createMerchant(client)
        val customer = loginCustomer(client)
        val product = products(client, customer).first { it.skus.size >= 2 }
        val request = orderRequest(
            product.skus[0].id to 1,
            product.skus[1].id to 1,
        )
        val first = createOrder(client, customer, request)
        val secondResponse = client.post("/api/customer/orders") {
            header(HttpHeaders.Authorization, "Bearer ${customer.token}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CreateOrderRequest.serializer(), request))
        }
        assertEquals(HttpStatusCode.Created, secondResponse.status)
        val second = json.decodeFromString(OrderDto.serializer(), secondResponse.bodyAsText())
        assertEquals(first.id, second.id)
        val listed = json.decodeFromString(
            ListSerializer(OrderDto.serializer()),
            client.getText("/api/customer/orders", customer.token),
        )
        assertEquals(1, listed.size)
        postOrder(client, "/api/merchant/orders/${first.id}/reject", merchant.token)
    }

    @Test
    fun `account deletion is blocked by unfinished order and anonymizes completed history`() =
        withTestServer { client, database ->
            createMerchant(client)
            val customer = loginCustomer(client)
            val product = products(client, customer).first { it.skus.size >= 2 }
            val order = createOrder(
                client,
                customer,
                orderRequest(product.skus[0].id to 1, product.skus[1].id to 1),
            )
            val blocked = client.delete("/api/customer/account") {
                header(HttpHeaders.Authorization, "Bearer ${customer.token}")
            }
            assertEquals(HttpStatusCode.BadRequest, blocked.status)

            client.post("/api/customer/orders/${order.id}/cancel") {
                header(HttpHeaders.Authorization, "Bearer ${customer.token}")
                contentType(ContentType.Application.Json)
                setBody(
                    json.encodeToString(
                        CancelByCustomerRequest.serializer(),
                        CancelByCustomerRequest("不再需要"),
                    ),
                )
            }
            val deleted = client.delete("/api/customer/account") {
                header(HttpHeaders.Authorization, "Bearer ${customer.token}")
            }
            assertEquals(HttpStatusCode.OK, deleted.status)
            database.connection().use { connection ->
                connection.prepareStatement(
                    "SELECT customer_name_snapshot, phone, address FROM orders WHERE id = ?",
                ).use {
                    it.setString(1, order.id)
                    it.executeQuery().use { rs ->
                        assertTrue(rs.next())
                        assertEquals("已注销用户", rs.getString(1))
                        assertEquals("已匿名", rs.getString(2))
                        assertEquals("已匿名", rs.getString(3))
                    }
                }
            }
        }

    @Test
    fun `malformed json returns a client error`() = withTestServer { client, _ ->
        val response = client.post("/api/auth/customer") {
            contentType(ContentType.Application.Json)
            setBody("{")
        }
        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun `customer and merchant tokens cannot cross role boundaries`() = withTestServer { client, _ ->
        val merchant = createMerchant(client)
        val customer = loginCustomer(client)
        val anonymous = client.get("/api/customer/products")
        assertEquals(HttpStatusCode.Unauthorized, anonymous.status)
        val customerOnMerchant = client.get("/api/merchant/orders") {
            header(HttpHeaders.Authorization, "Bearer ${customer.token}")
        }
        assertEquals(HttpStatusCode.Unauthorized, customerOnMerchant.status)
        val merchantOnCustomer = client.get("/api/customer/orders") {
            header(HttpHeaders.Authorization, "Bearer ${merchant.token}")
        }
        assertEquals(HttpStatusCode.Unauthorized, merchantOnCustomer.status)
    }

    @Test
    fun `merchant password change keeps current session and rotates login credential`() =
        withTestServer { client, _ ->
            val merchant = createMerchant(client)
            val wrong = client.post("/api/merchant/password") {
                header(HttpHeaders.Authorization, "Bearer ${merchant.token}")
                contentType(ContentType.Application.Json)
                setBody(
                    json.encodeToString(
                        ChangePasswordRequest.serializer(),
                        ChangePasswordRequest("WrongPass88", "NewStrong88"),
                    ),
                )
            }
            assertEquals(HttpStatusCode.BadRequest, wrong.status)
            val changed = client.post("/api/merchant/password") {
                header(HttpHeaders.Authorization, "Bearer ${merchant.token}")
                contentType(ContentType.Application.Json)
                setBody(
                    json.encodeToString(
                        ChangePasswordRequest.serializer(),
                        ChangePasswordRequest("StrongPass88", "NewStrong88"),
                    ),
                )
            }
            assertEquals(HttpStatusCode.OK, changed.status)
            assertEquals(
                HttpStatusCode.OK,
                client.get("/api/merchant/products") {
                    header(HttpHeaders.Authorization, "Bearer ${merchant.token}")
                }.status,
            )
            suspend fun login(password: String): HttpStatusCode =
                client.post("/api/auth/merchant") {
                    contentType(ContentType.Application.Json)
                    setBody(
                        json.encodeToString(
                            MerchantLoginRequest.serializer(),
                            MerchantLoginRequest("boss", password),
                        ),
                    )
                }.status
            assertEquals(HttpStatusCode.Unauthorized, login("StrongPass88"))
            assertEquals(HttpStatusCode.OK, login("NewStrong88"))
        }

    @Test
    fun `store config changes apply only to new orders`() = withTestServer { client, _ ->
        val merchant = createMerchant(client)
        val customer = loginCustomer(client)
        val product = products(client, customer).first { it.skus.size >= 2 }
        val request = orderRequest(product.skus[0].id to 1, product.skus[1].id to 1)
        val first = createOrder(client, customer, request)
        assertEquals(500, first.deliveryFeeCents)

        val updated = client.put("/api/merchant/store-config") {
            header(HttpHeaders.Authorization, "Bearer ${merchant.token}")
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    StoreConfigUpdateRequest.serializer(),
                    StoreConfigUpdateRequest(5_000, 900),
                ),
            )
        }
        assertEquals(HttpStatusCode.OK, updated.status)
        val second = createOrder(
            client,
            customer,
            request.copy(clientOrderId = "test-${System.nanoTime()}"),
        )
        assertEquals(500, first.deliveryFeeCents)
        assertEquals(900, second.deliveryFeeCents)
    }

    @Test
    fun `customers cannot read another customer order`() = withTestServer { client, _ ->
        createMerchant(client)
        val firstCustomer = loginCustomer(client)
        val secondCustomer = loginCustomer(client, "另一位客户", "13900139000")
        val product = products(client, firstCustomer).first { it.skus.size >= 2 }
        val order = createOrder(
            client,
            firstCustomer,
            orderRequest(product.skus[0].id to 1, product.skus[1].id to 1),
        )
        val forbidden = client.get("/api/customer/orders/${order.id}") {
            header(HttpHeaders.Authorization, "Bearer ${secondCustomer.token}")
        }
        assertEquals(HttpStatusCode.NotFound, forbidden.status)
        val secondOrders = json.decodeFromString(
            ListSerializer(OrderDto.serializer()),
            client.getText("/api/customer/orders", secondCustomer.token),
        )
        assertTrue(secondOrders.isEmpty())
    }

    @Test
    fun `scheduled rules cancel stale orders and mark payment abnormal`() =
        withTestServer { client, database ->
            val merchant = createMerchant(client)
            val customer = loginCustomer(client)
            val product = products(client, customer).first { it.skus.size >= 2 }
            val firstSku = product.skus[0]
            val secondSku = product.skus[1]

            val stale = createOrder(
                client,
                customer,
                orderRequest(firstSku.id to 1, secondSku.id to 1),
            )
            database.connection().use { connection ->
                connection.prepareStatement("UPDATE orders SET created_at = ? WHERE id = ?").use {
                    it.setString(1, Instant.now().minus(80, ChronoUnit.HOURS).toString())
                    it.setString(2, stale.id)
                    it.executeUpdate()
                }
            }
            val paidOrder = createOrder(
                client,
                customer,
                orderRequest(firstSku.id to 1, secondSku.id to 1),
            )
            postOrder(client, "/api/merchant/orders/${paidOrder.id}/accept", merchant.token)
            postOrder(client, "/api/customer/orders/${paidOrder.id}/declare-payment", customer.token)
            database.connection().use { connection ->
                val old = Instant.now().minus(80, ChronoUnit.HOURS).toString()
                connection.prepareStatement(
                    "UPDATE orders SET payment_declared_at = ? WHERE id = ?",
                ).use {
                    it.setString(1, old)
                    it.setString(2, paidOrder.id)
                    it.executeUpdate()
                }
                connection.prepareStatement(
                    "UPDATE payment_reminder SET declared_at = ? WHERE order_id = ?",
                ).use {
                    it.setString(1, old)
                    it.setString(2, paidOrder.id)
                    it.executeUpdate()
                }
            }

            val result = OrderRepository(database).runScheduledRules()
            assertEquals(1, result.cancelledOrders)
            assertEquals(1, result.abnormalOrders)
            val staleAfter = json.decodeFromString(
                OrderDto.serializer(),
                client.getText("/api/customer/orders/${stale.id}", customer.token),
            )
            assertEquals(OrderStatus.CANCELLED, staleAfter.status)
            // Customer refreshes must not consume the merchant's reminder.
            client.getText("/api/customer/orders/${paidOrder.id}", customer.token)
            val paidAfter = json.decodeFromString(
                OrderDto.serializer(),
                client.getText("/api/merchant/orders/${paidOrder.id}", merchant.token),
            )
            assertEquals(OrderStatus.PENDING_CONFIRM, paidAfter.status)
            assertTrue(paidAfter.abnormal)
            assertTrue(paidAfter.paymentReminderDue)
            val secondMerchantRefresh = json.decodeFromString(
                OrderDto.serializer(),
                client.getText("/api/merchant/orders/${paidOrder.id}", merchant.token),
            )
            assertEquals(false, secondMerchantRefresh.paymentReminderDue)
        }

    private fun withTestServer(
        block: suspend io.ktor.server.testing.ApplicationTestBuilder.(
            HttpClient,
            Database,
        ) -> Unit,
    ) {
        val config = AppConfig(
            dataDir = Files.createTempDirectory("jinghe-server-test-"),
            port = 0,
            seedDemoData = true,
        )
        val database = Database(config)
        database.initialize()
        try {
            testApplication {
                application {
                    module(config, database, startBackgroundJobs = false)
                }
                block(client, database)
            }
        } finally {
            config.dataDir.deleteRecursively()
        }
    }

    private suspend fun createMerchant(client: HttpClient): AuthResponse {
        val response = client.post("/api/setup/merchant") {
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    MerchantSetupRequest.serializer(),
                    MerchantSetupRequest("StrongPass88"),
                ),
            )
        }
        assertEquals(HttpStatusCode.Created, response.status)
        return json.decodeFromString(AuthResponse.serializer(), response.bodyAsText())
    }

    private suspend fun loginCustomer(
        client: HttpClient,
        name: String = "测试客户",
        phone: String = "13800138000",
    ): AuthResponse {
        val response = client.post("/api/auth/customer") {
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    CustomerLoginRequest.serializer(),
                    CustomerLoginRequest(name, phone),
                ),
            )
        }
        assertEquals(HttpStatusCode.OK, response.status)
        return json.decodeFromString(AuthResponse.serializer(), response.bodyAsText())
    }

    private suspend fun products(client: HttpClient, auth: AuthResponse): List<ProductDto> {
        val path = if (auth.role.name == "MERCHANT") "/api/merchant/products" else "/api/customer/products"
        return json.decodeFromString(
            ListSerializer(ProductDto.serializer()),
            client.getText(path, auth.token),
        )
    }

    private suspend fun createOrder(
        client: HttpClient,
        customer: AuthResponse,
        request: CreateOrderRequest,
    ): OrderDto {
        val response = client.post("/api/customer/orders") {
            header(HttpHeaders.Authorization, "Bearer ${customer.token}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CreateOrderRequest.serializer(), request))
        }
        assertEquals(HttpStatusCode.Created, response.status)
        return json.decodeFromString(OrderDto.serializer(), response.bodyAsText())
    }

    private suspend fun postOrder(client: HttpClient, path: String, token: String): OrderDto {
        val response = client.post(path) {
            header(HttpHeaders.Authorization, "Bearer $token")
        }
        assertEquals(HttpStatusCode.OK, response.status)
        return json.decodeFromString(OrderDto.serializer(), response.bodyAsText())
    }

    private suspend fun HttpClient.getText(path: String, token: String): String {
        val response = get(path) {
            header(HttpHeaders.Authorization, "Bearer $token")
        }
        assertEquals(HttpStatusCode.OK, response.status)
        return response.bodyAsText()
    }

    private fun orderRequest(vararg lines: Pair<String, Int>): CreateOrderRequest =
        CreateOrderRequest(
            clientOrderId = "test-${System.nanoTime()}",
            items = lines.map { CartLineRequest(it.first, it.second) },
            recipient = "测试收货人",
            phone = "13800138000",
            address = "浙江省杭州市测试路 1 号",
            expectedDeliveryTime = "明天下午",
            saveAddress = false,
        )
}
