package com.jinghe.rice.server

import com.jinghe.rice.shared.model.CancelByCustomerRequest
import com.jinghe.rice.shared.model.CancelDecisionRequest
import com.jinghe.rice.shared.model.CancelRequestDto
import com.jinghe.rice.shared.model.CancelRequestStatus
import com.jinghe.rice.shared.model.CreateOrderRequest
import com.jinghe.rice.shared.model.OrderDto
import com.jinghe.rice.shared.model.OrderEventDto
import com.jinghe.rice.shared.model.OrderItemDto
import com.jinghe.rice.shared.model.OrderStateMachine
import com.jinghe.rice.shared.model.OrderStatus
import com.jinghe.rice.shared.model.RefundDto
import com.jinghe.rice.shared.model.RefundRequest
import com.jinghe.rice.shared.model.StatisticsDto
import com.jinghe.rice.shared.model.UpdateDeliveryRequest
import java.sql.Connection
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

class OrderRepository(private val database: Database) {
    fun create(customerId: String, request: CreateOrderRequest): OrderDto = database.transaction { connection ->
        validateDelivery(
            request.recipient,
            request.phone,
            request.address,
            request.expectedDeliveryTime,
        )
        if (request.clientOrderId.length !in 8..80) {
            throw BusinessException("INVALID_IDEMPOTENCY_KEY", "客户端订单标识无效")
        }
        val existingId = connection.prepareStatement(
            "SELECT id FROM orders WHERE customer_id = ? AND client_order_id = ?",
        ).use {
            it.setString(1, customerId)
            it.setString(2, request.clientOrderId)
            it.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        }
        if (existingId != null) return@transaction loadOrderTx(connection, existingId)

        val grouped = request.items.groupBy { it.skuId }
            .mapValues { (_, lines) -> lines.sumOf { it.quantity } }
        if (grouped.isEmpty() || grouped.values.any { it !in 1..999 }) {
            throw BusinessException("INVALID_QUANTITY", "商品数量应在 1 至 999 之间")
        }
        if (grouped.size > 50) throw BusinessException("CART_LIMIT", "单次最多购买 50 个规格")

        val lines = grouped.map { (skuId, quantity) ->
            connection.prepareStatement(
                """
                SELECT s.id AS spu_id, s.name AS spu_name, s.archived,
                    k.id AS sku_id, k.variety, k.weight_kg, k.price_cents, k.stock,
                    k.listing_state
                FROM sku k JOIN spu s ON s.id = k.spu_id
                WHERE k.id = ?
                """.trimIndent(),
            ).use {
                it.setString(1, skuId)
                it.executeQuery().use { rs ->
                    if (!rs.next()) throw notFound("购物车中的商品已不存在")
                    if (rs.boolean("archived")) throw BusinessException("PRODUCT_UNAVAILABLE", "商品已归档")
                    if (rs.getString("listing_state") != "ON_SALE") {
                        throw BusinessException("PRODUCT_UNAVAILABLE", "${rs.getString("spu_name")} 当前不可购买")
                    }
                    val stock = rs.getInt("stock")
                    if (stock < quantity) {
                        throw BusinessException(
                            "STOCK_INSUFFICIENT",
                            "${rs.getString("spu_name")} ${rs.getString("variety")} 库存不足",
                        )
                    }
                    OrderLine(
                        spuId = rs.getString("spu_id"),
                        skuId = rs.getString("sku_id"),
                        spuName = rs.getString("spu_name"),
                        variety = rs.getString("variety"),
                        weightKg = rs.getDouble("weight_kg"),
                        unitPriceCents = rs.getLong("price_cents"),
                        quantity = quantity,
                    )
                }
            }
        }
        val subtotal = lines.sumOf { it.subtotalCents }
        val (minimum, deliveryFee) = connection.prepareStatement(
            "SELECT minimum_order_cents, delivery_fee_cents FROM merchant_user LIMIT 1",
        ).use {
            it.executeQuery().use { rs ->
                if (!rs.next()) 5000L to 500L
                else rs.getLong(1) to rs.getLong(2)
            }
        }
        if (subtotal < minimum) {
            throw BusinessException(
                "MINIMUM_NOT_MET",
                "商品小计未达到起送金额，还差 ${minimum - subtotal} 分",
            )
        }

        val orderId = UUID.randomUUID().toString()
        val orderNo = newOrderNo()
        val total = subtotal + deliveryFee
        val customerName = connection.prepareStatement(
            "SELECT name, phone FROM customer WHERE id = ? AND status = 'ACTIVE'",
        ).use {
            it.setString(1, customerId)
            it.executeQuery().use { rs ->
                if (!rs.next()) throw unauthorized("客户账号不可用")
                rs.getString("name") to rs.getString("phone")
            }
        }
        connection.prepareStatement(
            """
            INSERT INTO orders(
                id, order_no, customer_id, client_order_id,
                customer_name_snapshot, customer_phone_snapshot,
                items_subtotal_cents, delivery_fee_cents, total_cents,
                status, version, recipient, phone, address,
                expected_delivery_time, created_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING_ACCEPT', 0, ?, ?, ?, ?, ?)
            """.trimIndent(),
        ).use {
            it.setString(1, orderId)
            it.setString(2, orderNo)
            it.setString(3, customerId)
            it.setString(4, request.clientOrderId)
            it.setString(5, customerName.first)
            it.setString(6, customerName.second)
            it.setLong(7, subtotal)
            it.setLong(8, deliveryFee)
            it.setLong(9, total)
            it.setString(10, request.recipient.trim())
            it.setString(11, request.phone.trim())
            it.setString(12, request.address.trim())
            it.setString(13, request.expectedDeliveryTime.trim())
            it.setString(14, nowIso())
            it.executeUpdate()
        }
        lines.forEach { line ->
            connection.prepareStatement(
                """
                INSERT INTO order_item(
                    id, order_id, spu_id, sku_id, spu_name_snapshot,
                    variety_snapshot, weight_kg_snapshot, unit_price_cents,
                    quantity, subtotal_cents
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
            ).use {
                it.setString(1, UUID.randomUUID().toString())
                it.setString(2, orderId)
                it.setString(3, line.spuId)
                it.setString(4, line.skuId)
                it.setString(5, line.spuName)
                it.setString(6, line.variety)
                it.setDouble(7, line.weightKg)
                it.setLong(8, line.unitPriceCents)
                it.setInt(9, line.quantity)
                it.setLong(10, line.subtotalCents)
                it.executeUpdate()
            }
        }
        addEvent(connection, orderId, "CREATED", "客户提交订单，等待商户接单")
        if (request.saveAddress) {
            saveOrderAddress(connection, customerId, request)
        }
        loadOrderTx(connection, orderId)
    }

    fun customerOrders(customerId: String): List<OrderDto> = database.connection().use { connection ->
        val ids = connection.prepareStatement(
            "SELECT id FROM orders WHERE customer_id = ? ORDER BY created_at DESC",
        ).use {
            it.setString(1, customerId)
            it.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
        }
        ids.map { loadOrderTx(connection, it) }
    }

    fun customerOrder(customerId: String, id: String): OrderDto =
        database.connection().use { connection ->
            loadOrderTx(connection, id, expectedCustomerId = customerId)
        }

    fun updateDelivery(customerId: String, id: String, request: UpdateDeliveryRequest): OrderDto =
        database.transaction { connection ->
            validateDelivery(request.recipient, request.phone, request.address, request.expectedDeliveryTime)
            val changed = connection.prepareStatement(
                """
                UPDATE orders SET recipient = ?, phone = ?, address = ?,
                    expected_delivery_time = ?, version = version + 1
                WHERE id = ? AND customer_id = ? AND status = 'PENDING_ACCEPT'
                """.trimIndent(),
            ).use {
                it.setString(1, request.recipient.trim())
                it.setString(2, request.phone.trim())
                it.setString(3, request.address.trim())
                it.setString(4, request.expectedDeliveryTime.trim())
                it.setString(5, id)
                it.setString(6, customerId)
                it.executeUpdate()
            }
            if (changed == 0) throw invalidState("只有待接单订单可以修改配送信息")
            addEvent(connection, id, "DELIVERY_UPDATED", "客户修改了配送信息")
            loadOrderTx(connection, id, customerId)
        }

    fun cancelByCustomer(customerId: String, id: String, request: CancelByCustomerRequest): OrderDto =
        database.transaction { connection ->
            val order = orderRow(connection, id, customerId)
            if (!OrderStateMachine.canCustomerCancel(order.status)) {
                throw invalidState("商户接单后请提交取消申请")
            }
            changeStatus(
                connection, id, order.status, OrderStatus.CANCELLED,
                "cancelled_at", "cancel_reason", request.reason.trim().ifBlank { "客户主动取消" },
            )
            addEvent(connection, id, "CANCELLED", "客户取消订单：${request.reason.trim().ifBlank { "未填写原因" }}")
            loadOrderTx(connection, id, customerId)
        }

    fun requestCancel(customerId: String, id: String, request: CancelByCustomerRequest): OrderDto =
        database.transaction { connection ->
            val order = orderRow(connection, id, customerId)
            if (!OrderStateMachine.canCustomerRequestCancel(order.status)) {
                throw invalidState("当前状态不能申请取消")
            }
            if (request.reason.isBlank()) throw BusinessException("REASON_REQUIRED", "请填写取消原因")
            val pending = connection.prepareStatement(
                "SELECT COUNT(*) FROM cancel_request WHERE order_id = ? AND status = 'PENDING'",
            ).use {
                it.setString(1, id)
                it.executeQuery().use { rs -> rs.next(); rs.getInt(1) }
            }
            if (pending > 0) throw BusinessException("CANCEL_REQUEST_EXISTS", "已有待处理的取消申请")
            connection.prepareStatement(
                """
                INSERT INTO cancel_request(
                    id, order_id, reason, status, merchant_note, created_at
                ) VALUES (?, ?, ?, 'PENDING', '', ?)
                """.trimIndent(),
            ).use {
                it.setString(1, UUID.randomUUID().toString())
                it.setString(2, id)
                it.setString(3, request.reason.trim())
                it.setString(4, nowIso())
                it.executeUpdate()
            }
            addEvent(connection, id, "CANCEL_REQUESTED", "客户申请取消：${request.reason.trim()}")
            loadOrderTx(connection, id, customerId)
        }

    fun declarePayment(customerId: String, id: String): OrderDto = database.transaction { connection ->
        val order = orderRow(connection, id, customerId)
        if (!OrderStateMachine.canDeclarePayment(order.status)) {
            throw invalidState("只有待支付订单可以申报付款")
        }
        val now = nowIso()
        changeStatus(
            connection, id, order.status, OrderStatus.PENDING_CONFIRM,
            "payment_declared_at", null, null, now = now,
        )
        connection.prepareStatement(
            """
            INSERT INTO payment_reminder(order_id, declared_at)
            VALUES (?, ?)
            ON CONFLICT(order_id) DO UPDATE SET declared_at = excluded.declared_at
            """.trimIndent(),
        ).use {
            it.setString(1, id)
            it.setString(2, now)
            it.executeUpdate()
        }
        addEvent(connection, id, "PAYMENT_DECLARED", "客户申报已完成线下付款，等待人工核实")
        loadOrderTx(connection, id, customerId)
    }

    fun merchantOrders(status: OrderStatus?, abnormalOnly: Boolean): List<OrderDto> =
        database.connection().use { connection ->
            val reminderDueIds = refreshPaymentReminders(connection)
            val clauses = buildList {
                if (status != null) add("status = ?")
                if (abnormalOnly) add("abnormal = 1")
            }
            val where = if (clauses.isEmpty()) "" else "WHERE ${clauses.joinToString(" AND ")}"
            connection.prepareStatement(
                "SELECT id FROM orders $where ORDER BY abnormal DESC, created_at DESC",
            ).use { statement ->
                if (status != null) statement.setString(1, status.name)
                idsFrom(statement)
            }.map { loadOrderTx(connection, it, reminderDueIds = reminderDueIds) }
        }

    fun merchantOrder(id: String): OrderDto = database.connection().use { connection ->
        val reminderDueIds = refreshPaymentReminders(connection)
        loadOrderTx(connection, id, reminderDueIds = reminderDueIds)
    }

    fun accept(id: String): OrderDto = database.transaction { connection ->
        val order = orderRow(connection, id, null)
        if (!OrderStateMachine.canMerchantAccept(order.status)) throw invalidState("订单不是待接单状态")
        val lines = reservationLines(connection, id)
        if (lines.isEmpty()) throw BusinessException("EMPTY_ORDER", "订单没有商品明细")
        val now = nowIso()
        lines.forEach { line ->
            val changed = connection.prepareStatement(
                """
                UPDATE sku
                SET stock = stock - ?,
                    listing_state = CASE
                        WHEN listing_state = 'MANUAL_OFF' THEN 'MANUAL_OFF'
                        WHEN stock - ? <= 0 THEN 'SOLD_OUT'
                        ELSE 'ON_SALE'
                    END,
                    off_shelf_reason = CASE
                        WHEN listing_state = 'MANUAL_OFF' THEN off_shelf_reason
                        WHEN stock - ? <= 0 THEN '售罄自动下架'
                        ELSE NULL
                    END,
                    updated_at = ?
                WHERE id = ? AND stock >= ?
                """.trimIndent(),
            ).use {
                it.setInt(1, line.quantity)
                it.setInt(2, line.quantity)
                it.setInt(3, line.quantity)
                it.setString(4, now)
                it.setString(5, line.skuId)
                it.setInt(6, line.quantity)
                it.executeUpdate()
            }
            if (changed != 1) {
                throw BusinessException(
                    "STOCK_INSUFFICIENT",
                    "“${line.spuName} / ${line.variety}”库存不足，整单未接单",
                    io.ktor.http.HttpStatusCode.Conflict,
                )
            }
            connection.prepareStatement(
                """
                INSERT INTO stock_reservation(id, order_id, sku_id, quantity, reserved_at)
                VALUES (?, ?, ?, ?, ?)
                """.trimIndent(),
            ).use {
                it.setString(1, UUID.randomUUID().toString())
                it.setString(2, id)
                it.setString(3, line.skuId)
                it.setInt(4, line.quantity)
                it.setString(5, now)
                it.executeUpdate()
            }
        }
        changeStatus(
            connection, id, order.status, OrderStatus.PENDING_PAYMENT,
            "accepted_at", null, null, now,
        )
        addEvent(connection, id, "ACCEPTED", "商户接单，已整单预占库存")
        loadOrderTx(connection, id)
    }

    fun reject(id: String, reason: String = ""): OrderDto = database.transaction { connection ->
        val order = orderRow(connection, id, null)
        if (!OrderStateMachine.canMerchantReject(order.status)) throw invalidState("订单不是待接单状态")
        val text = reason.trim().ifBlank { "商户拒绝接单" }
        changeStatus(
            connection, id, order.status, OrderStatus.CANCELLED,
            "cancelled_at", "cancel_reason", text,
        )
        addEvent(connection, id, "REJECTED", "商户拒单：$text")
        loadOrderTx(connection, id)
    }

    fun cancelByMerchant(id: String): OrderDto = database.transaction { connection ->
        val order = orderRow(connection, id, null)
        if (!OrderStateMachine.canMerchantCancel(order.status)) {
            throw invalidState("只有客户尚未申报付款的待支付订单可以主动取消")
        }
        releaseInventory(connection, id)
        connection.prepareStatement(
            """
            UPDATE cancel_request SET status = 'APPROVED', merchant_note = '商户主动取消',
                handled_at = ?
            WHERE order_id = ? AND status = 'PENDING'
            """.trimIndent(),
        ).use {
            it.setString(1, nowIso())
            it.setString(2, id)
            it.executeUpdate()
        }
        changeStatus(
            connection, id, order.status, OrderStatus.CANCELLED,
            "cancelled_at", "cancel_reason", "商户主动取消",
        )
        addEvent(connection, id, "MERCHANT_CANCELLED", "商户主动取消订单，整单库存已释放")
        loadOrderTx(connection, id)
    }

    fun decideCancelRequest(id: String, request: CancelDecisionRequest): OrderDto =
        database.transaction { connection ->
            val order = orderRow(connection, id, null)
            if (order.status != OrderStatus.PENDING_PAYMENT) {
                throw invalidState("订单已离开待支付状态")
            }
            val requestId = connection.prepareStatement(
                "SELECT id FROM cancel_request WHERE order_id = ? AND status = 'PENDING' ORDER BY created_at DESC LIMIT 1",
            ).use {
                it.setString(1, id)
                it.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
            } ?: throw notFound("没有待处理的取消申请")
            val now = nowIso()
            if (request.approved) {
                connection.prepareStatement(
                    """
                    UPDATE cancel_request SET status = 'APPROVED', merchant_note = ?, handled_at = ?
                    WHERE id = ?
                    """.trimIndent(),
                ).use {
                    it.setString(1, request.merchantNote.trim())
                    it.setString(2, now)
                    it.setString(3, requestId)
                    it.executeUpdate()
                }
                releaseInventory(connection, id)
                changeStatus(
                    connection, id, order.status, OrderStatus.CANCELLED,
                    "cancelled_at", "cancel_reason", "客户取消申请已获同意",
                )
                addEvent(connection, id, "CANCEL_APPROVED", "商户同意取消，整单库存已释放")
            } else {
                connection.prepareStatement(
                    """
                    UPDATE cancel_request SET status = 'REJECTED', merchant_note = ?, handled_at = ?
                    WHERE id = ?
                    """.trimIndent(),
                ).use {
                    it.setString(1, request.merchantNote.trim())
                    it.setString(2, now)
                    it.setString(3, requestId)
                    it.executeUpdate()
                }
                connection.prepareStatement(
                    "UPDATE orders SET version = version + 1 WHERE id = ?",
                ).use {
                    it.setString(1, id)
                    it.executeUpdate()
                }
                addEvent(
                    connection, id, "CANCEL_REJECTED",
                    "商户拒绝取消申请${request.merchantNote.takeIf { it.isNotBlank() }?.let { "：$it" } ?: ""}",
                )
            }
            loadOrderTx(connection, id)
        }

    fun confirmPayment(id: String): OrderDto = database.transaction { connection ->
        val order = orderRow(connection, id, null)
        if (!OrderStateMachine.canConfirmPayment(order.status)) {
            throw invalidState("只有待商户确认的订单可以确认收款")
        }
        connection.prepareStatement(
            """
            UPDATE orders SET status = 'COMPLETED', actual_paid_cents = total_cents,
                confirmed_at = ?, version = version + 1
            WHERE id = ? AND status = 'PENDING_CONFIRM'
            """.trimIndent(),
        ).use {
            it.setString(1, nowIso())
            it.setString(2, id)
            if (it.executeUpdate() != 1) throw invalidState()
        }
        connection.prepareStatement(
            "UPDATE payment_reminder SET last_reminder_at = NULL WHERE order_id = ?",
        ).use {
            it.setString(1, id)
            it.executeUpdate()
        }
        addEvent(connection, id, "PAYMENT_CONFIRMED", "商户核实到账，订单已完成")
        loadOrderTx(connection, id)
    }

    fun refund(id: String, request: RefundRequest, operatorId: String): OrderDto = database.transaction { connection ->
        val order = orderRow(connection, id, null)
        if (!OrderStateMachine.canRefund(order.status, order.refunded)) {
            throw invalidState("只有未退款的已完成订单可以退款")
        }
        if (request.amountCents <= 0 || request.amountCents > order.actualPaidCents) {
            throw BusinessException("INVALID_REFUND", "退款金额不能超过已确认收款金额")
        }
        if (request.reason.isBlank()) throw BusinessException("REASON_REQUIRED", "请填写退款原因")
        connection.prepareStatement(
            """
            INSERT INTO refund_record(id, order_id, amount_cents, reason, operator_id, created_at)
            VALUES (?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        ).use {
            it.setString(1, UUID.randomUUID().toString())
            it.setString(2, id)
            it.setLong(3, request.amountCents)
            it.setString(4, request.reason.trim())
            it.setString(5, operatorId)
            it.setString(6, nowIso())
            it.executeUpdate()
        }
        connection.prepareStatement(
            """
            UPDATE orders SET refunded = 1, refunded_amount_cents = ?, version = version + 1
            WHERE id = ?
            """.trimIndent(),
        ).use {
            it.setLong(1, request.amountCents)
            it.setString(2, id)
            it.executeUpdate()
        }
        addEvent(
            connection, id, "REFUNDED",
            "登记线下退款 ${request.amountCents} 分：${request.reason.trim()}",
        )
        loadOrderTx(connection, id)
    }

    fun statistics(days: Int): StatisticsDto {
        val from = rangeStartIso(days)
        val to = Instant.now().toString()
        database.connection().use { connection ->
            val completedOrders = connection.prepareStatement(
                "SELECT COUNT(*), COALESCE(SUM(items_subtotal_cents), 0) FROM orders WHERE status = 'COMPLETED' AND confirmed_at >= ?",
            ).use {
                it.setString(1, from)
                it.executeQuery().use { rs ->
                    if (rs.next()) rs.getInt(1) to rs.getLong(2) else 0 to 0L
                }
            }
            val refunds = connection.prepareStatement(
                "SELECT COALESCE(SUM(amount_cents), 0) FROM refund_record WHERE created_at >= ?",
            ).use {
                it.setString(1, from)
                it.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 0L }
            }
            return StatisticsDto(from, to, completedOrders.first, completedOrders.second, refunds)
        }
    }

    fun deleteCustomerAccount(customerId: String) {
        database.transaction { connection ->
            val unfinished = connection.prepareStatement(
                """
                SELECT COUNT(*) FROM orders
                WHERE customer_id = ? AND status IN ('PENDING_ACCEPT', 'PENDING_PAYMENT', 'PENDING_CONFIRM')
                """.trimIndent(),
            ).use {
                it.setString(1, customerId)
                it.executeQuery().use { rs -> rs.next(); rs.getInt(1) }
            }
            if (unfinished > 0) {
                throw BusinessException("UNFINISHED_ORDERS", "仍有未完成订单，暂时不能注销账号")
            }
            connection.prepareStatement(
                """
                UPDATE orders SET customer_name_snapshot = '已注销用户',
                    customer_phone_snapshot = '已匿名', recipient = '已匿名',
                    phone = '已匿名', address = '已匿名', version = version + 1
                WHERE customer_id = ?
                """.trimIndent(),
            ).use {
                it.setString(1, customerId)
                it.executeUpdate()
            }
            connection.prepareStatement("DELETE FROM customer_address WHERE customer_id = ?").use {
                it.setString(1, customerId)
                it.executeUpdate()
            }
            connection.prepareStatement(
                """
                UPDATE customer SET name = '已注销用户', phone = ?,
                    status = 'DELETED', deleted_at = ?
                WHERE id = ?
                """.trimIndent(),
            ).use {
                it.setString(1, "deleted:${UUID.randomUUID()}")
                it.setString(2, nowIso())
                it.setString(3, customerId)
                it.executeUpdate()
            }
            connection.prepareStatement(
                "UPDATE session SET revoked = 1 WHERE subject_id = ? AND role = 'CUSTOMER'",
            ).use {
                it.setString(1, customerId)
                it.executeUpdate()
            }
        }
    }

    fun runScheduledRules(): ScheduledResult {
        var cancelled = 0
        var abnormalities = 0
        database.connection().use { connection ->
            connection.autoCommit = false
            try {
                val staleIds = connection.prepareStatement(
                    """
                    SELECT id FROM orders
                    WHERE status = 'PENDING_ACCEPT' AND created_at < ?
                    """.trimIndent(),
                ).use {
                    it.setString(1, Instant.now().minus(72, ChronoUnit.HOURS).toString())
                    idsFrom(it)
                }
                staleIds.forEach { id ->
                    connection.prepareStatement(
                        """
                        UPDATE orders SET status = 'CANCELLED', cancelled_at = ?,
                            cancel_reason = '超过 72 小时未接单，系统自动取消', version = version + 1
                        WHERE id = ? AND status = 'PENDING_ACCEPT'
                        """.trimIndent(),
                    ).use {
                        it.setString(1, nowIso())
                        it.setString(2, id)
                        cancelled += it.executeUpdate()
                    }
                    addEvent(connection, id, "AUTO_CANCELLED", "超过 72 小时未接单，系统自动取消")
                }
                val abnormalIds = connection.prepareStatement(
                    """
                    SELECT order_id FROM payment_reminder
                    WHERE abnormal_at IS NULL AND declared_at < ?
                    """.trimIndent(),
                ).use {
                    it.setString(1, Instant.now().minus(72, ChronoUnit.HOURS).toString())
                    idsFrom(it)
                }
                abnormalIds.forEach { id ->
                    connection.prepareStatement(
                        "UPDATE orders SET abnormal = 1, version = version + 1 WHERE id = ? AND status = 'PENDING_CONFIRM'",
                    ).use {
                        it.setString(1, id)
                        abnormalities += it.executeUpdate()
                    }
                    connection.prepareStatement(
                        "UPDATE payment_reminder SET abnormal_at = ? WHERE order_id = ?",
                    ).use {
                        it.setString(1, nowIso())
                        it.setString(2, id)
                        it.executeUpdate()
                    }
                    addEvent(connection, id, "MARKED_ABNORMAL", "申报付款超过 72 小时仍未确认，标记异常")
                }
                connection.commit()
            } catch (error: Throwable) {
                connection.rollback()
                throw error
            } finally {
                connection.autoCommit = true
            }
        }
        return ScheduledResult(cancelled, abnormalities)
    }

    private fun validateDelivery(recipient: String, phone: String, address: String, expected: String) {
        if (recipient.isBlank() || phone.isBlank() || address.isBlank() || expected.isBlank()) {
            throw BusinessException("INVALID_DELIVERY", "收货人、电话、地址和期望送达时间均为必填")
        }
        if (!com.jinghe.rice.shared.model.Validation.phone(phone).valid) {
            throw BusinessException("INVALID_DELIVERY", "联系电话应为 11 位手机号")
        }
        if (recipient.length > 30 || address.length > 300 || expected.length > 100) {
            throw BusinessException("INVALID_DELIVERY", "配送信息过长")
        }
    }

    private fun saveOrderAddress(connection: Connection, customerId: String, request: CreateOrderRequest) {
        connection.prepareStatement(
            """
            INSERT INTO customer_address(
                id, customer_id, recipient, phone, detail, is_default, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, 0, ?, ?)
            """.trimIndent(),
        ).use {
            it.setString(1, UUID.randomUUID().toString())
            it.setString(2, customerId)
            it.setString(3, request.recipient.trim())
            it.setString(4, request.phone.trim())
            it.setString(5, request.address.trim())
            it.setString(6, nowIso())
            it.setString(7, nowIso())
            it.executeUpdate()
        }
    }

    private fun orderRow(connection: Connection, id: String, customerId: String?): OrderRow {
        val condition = if (customerId == null) "" else "AND customer_id = ?"
        return connection.prepareStatement(
            """
            SELECT id, status, refunded, actual_paid_cents
            FROM orders WHERE id = ? $condition
            """.trimIndent(),
        ).use {
            it.setString(1, id)
            if (customerId != null) it.setString(2, customerId)
            it.executeQuery().use { rs ->
                if (!rs.next()) throw notFound("订单不存在")
                OrderRow(
                    id = rs.getString("id"),
                    status = OrderStatus.valueOf(rs.getString("status")),
                    refunded = rs.boolean("refunded"),
                    actualPaidCents = rs.getLong("actual_paid_cents").takeIf { !rs.wasNull() } ?: 0L,
                )
            }
        }
    }

    private fun changeStatus(
        connection: Connection,
        id: String,
        expected: OrderStatus,
        target: OrderStatus,
        timestampColumn: String?,
        reasonColumn: String?,
        reason: String?,
        now: String = nowIso(),
    ) {
        val assignments = buildList {
            add("status = ?")
            add("version = version + 1")
            if (timestampColumn != null) add("$timestampColumn = ?")
            if (reasonColumn != null) add("$reasonColumn = ?")
        }
        connection.prepareStatement(
            "UPDATE orders SET ${assignments.joinToString(", ")} WHERE id = ? AND status = ?",
        ).use {
            var index = 1
            it.setString(index++, target.name)
            if (timestampColumn != null) it.setString(index++, now)
            if (reasonColumn != null) it.setString(index++, reason)
            it.setString(index++, id)
            it.setString(index, expected.name)
            if (it.executeUpdate() != 1) throw invalidState("订单状态已被其他操作更新，请刷新后重试")
        }
    }

    private fun reservationLines(connection: Connection, orderId: String): List<ReservationLine> =
        connection.prepareStatement(
            """
            SELECT oi.sku_id, oi.quantity,
                oi.spu_name_snapshot AS spu_name, oi.variety_snapshot AS variety
            FROM order_item oi WHERE oi.order_id = ?
            ORDER BY oi.sku_id
            """.trimIndent(),
        ).use {
            it.setString(1, orderId)
            it.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(
                        ReservationLine(
                            rs.getString("sku_id"),
                            rs.getString("spu_name"),
                            rs.getString("variety"),
                            rs.getInt("quantity"),
                        ),
                    )
                }
            }
        }

    private fun releaseInventory(connection: Connection, orderId: String) {
        val reservations = connection.prepareStatement(
            "SELECT id, sku_id, quantity FROM stock_reservation WHERE order_id = ? AND released_at IS NULL",
        ).use {
            it.setString(1, orderId)
            it.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(Triple(rs.getString("id"), rs.getString("sku_id"), rs.getInt("quantity")))
                }
            }
        }
        reservations.forEach { (reservationId, skuId, quantity) ->
            connection.prepareStatement(
                """
                UPDATE sku SET stock = stock + ?,
                    listing_state = CASE WHEN listing_state = 'SOLD_OUT' THEN 'ON_SALE' ELSE listing_state END,
                    off_shelf_reason = CASE WHEN listing_state = 'SOLD_OUT' THEN NULL ELSE off_shelf_reason END,
                    updated_at = ?
                WHERE id = ?
                """.trimIndent(),
            ).use {
                it.setInt(1, quantity)
                it.setString(2, nowIso())
                it.setString(3, skuId)
                it.executeUpdate()
            }
            connection.prepareStatement(
                "UPDATE stock_reservation SET released_at = ? WHERE id = ?",
            ).use {
                it.setString(1, nowIso())
                it.setString(2, reservationId)
                it.executeUpdate()
            }
        }
    }

    private fun loadOrderTx(
        connection: Connection,
        id: String,
        expectedCustomerId: String? = null,
        reminderDueIds: Set<String> = emptySet(),
    ): OrderDto {
        val condition = if (expectedCustomerId == null) "" else "AND o.customer_id = ?"
        return connection.prepareStatement(
            """
            SELECT o.*, r.amount_cents AS refund_amount, r.reason AS refund_reason,
                r.created_at AS refund_created_at,
                cr.reason AS cancel_reason_text, cr.status AS cancel_request_status,
                cr.merchant_note AS cancel_merchant_note, cr.created_at AS cancel_created_at,
                pr.last_reminder_at, pr.abnormal_at, pr.declared_at AS reminder_declared_at
            FROM orders o
            LEFT JOIN refund_record r ON r.order_id = o.id
            LEFT JOIN cancel_request cr ON cr.id = (
                SELECT id FROM cancel_request WHERE order_id = o.id ORDER BY created_at DESC LIMIT 1
            )
            LEFT JOIN payment_reminder pr ON pr.order_id = o.id
            WHERE o.id = ? $condition
            """.trimIndent(),
        ).use { statement ->
            statement.setString(1, id)
            if (expectedCustomerId != null) statement.setString(2, expectedCustomerId)
            statement.executeQuery().use { rs ->
                if (!rs.next()) throw notFound("订单不存在")
                val items = connection.prepareStatement(
                    """
                    SELECT * FROM order_item WHERE order_id = ?
                    ORDER BY spu_name_snapshot, weight_kg_snapshot
                    """.trimIndent(),
                ).use {
                    it.setString(1, id)
                    it.executeQuery().use { rows ->
                        buildList {
                            while (rows.next()) add(
                                OrderItemDto(
                                    spuName = rows.getString("spu_name_snapshot"),
                                    skuVariety = rows.getString("variety_snapshot"),
                                    weightKg = rows.getDouble("weight_kg_snapshot"),
                                    unitPriceCents = rows.getLong("unit_price_cents"),
                                    quantity = rows.getInt("quantity"),
                                    subtotalCents = rows.getLong("subtotal_cents"),
                                ),
                            )
                        }
                    }
                }
                val events = connection.prepareStatement(
                    "SELECT event_type, description, created_at FROM order_event WHERE order_id = ? ORDER BY created_at",
                ).use {
                    it.setString(1, id)
                    it.executeQuery().use { rows ->
                        buildList {
                            while (rows.next()) add(
                                OrderEventDto(
                                    rows.getString("event_type"),
                                    rows.getString("description"),
                                    rows.getString("created_at"),
                                ),
                            )
                        }
                    }
                }
                val cancelRequest = rs.getString("cancel_request_status")?.let {
                    CancelRequestDto(
                        reason = rs.getString("cancel_reason_text"),
                        status = CancelRequestStatus.valueOf(it),
                        merchantNote = rs.getString("cancel_merchant_note") ?: "",
                        createdAt = rs.getString("cancel_created_at"),
                    )
                }
                val refund = rs.getLong("refund_amount").takeIf { !rs.wasNull() }?.let {
                    RefundDto(it, rs.getString("refund_reason"), rs.getString("refund_created_at"))
                }
                val declared = rs.getString("payment_declared_at")
                OrderDto(
                    id = id,
                    orderNo = rs.getString("order_no"),
                    customerName = rs.getString("customer_name_snapshot"),
                    status = OrderStatus.valueOf(rs.getString("status")),
                    itemsSubtotalCents = rs.getLong("items_subtotal_cents"),
                    deliveryFeeCents = rs.getLong("delivery_fee_cents"),
                    totalCents = rs.getLong("total_cents"),
                    actualPaidCents = rs.getLong("actual_paid_cents").takeIf { !rs.wasNull() },
                    recipient = rs.getString("recipient"),
                    phone = rs.getString("phone"),
                    address = rs.getString("address"),
                    expectedDeliveryTime = rs.getString("expected_delivery_time"),
                    items = items,
                    createdAt = rs.getString("created_at"),
                    acceptedAt = rs.getString("accepted_at"),
                    paymentDeclaredAt = declared,
                    confirmedAt = rs.getString("confirmed_at"),
                    cancelledAt = rs.getString("cancelled_at"),
                    cancelReason = rs.getString("cancel_reason"),
                    abnormal = rs.boolean("abnormal"),
                    refunded = rs.boolean("refunded"),
                    refund = refund,
                    cancelRequest = cancelRequest,
                    paymentReminderDue = id in reminderDueIds,
                    events = events,
                )
            }
        }
    }

    private fun refreshPaymentReminders(connection: Connection): Set<String> {
        val candidates = connection.prepareStatement(
            """
            SELECT order_id, declared_at, last_reminder_at, abnormal_at
            FROM payment_reminder
            WHERE order_id IN (SELECT id FROM orders WHERE status = 'PENDING_CONFIRM')
            """.trimIndent(),
        ).use { statement ->
            statement.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(
                        ReminderRow(
                            rs.getString("order_id"),
                            Instant.parse(rs.getString("declared_at")),
                            rs.getString("last_reminder_at")?.let(Instant::parse),
                            rs.getString("abnormal_at"),
                        ),
                    )
                }
            }
        }
        val now = Instant.now()
        val dueOrderIds = mutableSetOf<String>()
        candidates.forEach { row ->
            if (now.isAfter(row.declaredAt.plus(24, ChronoUnit.HOURS)) &&
                (row.lastReminderAt == null || now.isAfter(row.lastReminderAt.plus(24, ChronoUnit.HOURS)))
            ) {
                dueOrderIds += row.orderId
                connection.prepareStatement(
                    "UPDATE payment_reminder SET last_reminder_at = ? WHERE order_id = ?",
                ).use {
                    it.setString(1, now.toString())
                    it.setString(2, row.orderId)
                    it.executeUpdate()
                }
            }
            if (row.abnormalAt == null && now.isAfter(row.declaredAt.plus(72, ChronoUnit.HOURS))) {
                connection.prepareStatement(
                    "UPDATE orders SET abnormal = 1, version = version + 1 WHERE id = ? AND status = 'PENDING_CONFIRM'",
                ).use {
                    it.setString(1, row.orderId)
                    it.executeUpdate()
                }
                connection.prepareStatement(
                    "UPDATE payment_reminder SET abnormal_at = ? WHERE order_id = ?",
                ).use {
                    it.setString(1, now.toString())
                    it.setString(2, row.orderId)
                    it.executeUpdate()
                }
            }
        }
        return dueOrderIds
    }

    private fun addEvent(connection: Connection, orderId: String, type: String, description: String) {
        connection.prepareStatement(
            """
            INSERT INTO order_event(id, order_id, event_type, description, created_at)
            VALUES (?, ?, ?, ?, ?)
            """.trimIndent(),
        ).use {
            it.setString(1, UUID.randomUUID().toString())
            it.setString(2, orderId)
            it.setString(3, type)
            it.setString(4, description)
            it.setString(5, nowIso())
            it.executeUpdate()
        }
    }

    private fun idsFrom(statement: java.sql.PreparedStatement): List<String> =
        statement.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }

    private fun newOrderNo(): String {
        val stamp = java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
            .withZone(storeZone)
            .format(Instant.now())
        return "JH$stamp${UUID.randomUUID().toString().take(4).uppercase()}"
    }

    private data class OrderLine(
        val spuId: String,
        val skuId: String,
        val spuName: String,
        val variety: String,
        val weightKg: Double,
        val unitPriceCents: Long,
        val quantity: Int,
    ) {
        val subtotalCents: Long get() = unitPriceCents * quantity
    }

    private data class OrderRow(
        val id: String,
        val status: OrderStatus,
        val refunded: Boolean,
        val actualPaidCents: Long,
    )

    private data class ReservationLine(
        val skuId: String,
        val spuName: String,
        val variety: String,
        val quantity: Int,
    )

    private data class ReminderRow(
        val orderId: String,
        val declaredAt: Instant,
        val lastReminderAt: Instant?,
        val abnormalAt: String?,
    )
}

data class ScheduledResult(
    val cancelledOrders: Int,
    val abnormalOrders: Int,
)
