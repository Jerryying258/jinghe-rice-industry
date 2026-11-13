@file:OptIn(kotlin.io.path.ExperimentalPathApi::class)

package com.jinghe.rice.server

import java.nio.file.Files
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.io.path.deleteRecursively
import kotlin.test.Test
import kotlin.test.assertEquals

class StatisticsRangeTest {
    @Test
    fun `today seven day and thirty day statistics use confirmation time`() {
        val config = AppConfig(
            dataDir = Files.createTempDirectory("jinghe-stats-test-"),
            port = 0,
            seedDemoData = false,
        )
        val database = Database(config)
        database.initialize()
        try {
            val customerId = UUID.randomUUID().toString()
            database.connection().use { connection ->
                connection.prepareStatement(
                    """
                    INSERT INTO customer(id, name, phone, status, registered_at)
                    VALUES (?, '统计客户', '13900000000', 'ACTIVE', ?)
                    """.trimIndent(),
                ).use {
                    it.setString(1, customerId)
                    it.setString(2, nowIso())
                    it.executeUpdate()
                }
                insertCompletedOrder(connection, customerId, 100, Instant.now())
                insertCompletedOrder(connection, customerId, 200, Instant.now().minus(3, ChronoUnit.DAYS))
                insertCompletedOrder(connection, customerId, 300, Instant.now().minus(20, ChronoUnit.DAYS))
            }
            val todayOrderId = database.connection().use { connection ->
                connection.prepareStatement(
                    "SELECT id FROM orders WHERE items_subtotal_cents = 100 LIMIT 1",
                ).use {
                    it.executeQuery().use { rs -> rs.next(); rs.getString(1) }
                }
            }
            database.connection().use { connection ->
                connection.prepareStatement(
                    """
                    INSERT INTO refund_record(id, order_id, amount_cents, reason, created_at)
                    VALUES (?, ?, 50, '部分退款', ?)
                    """.trimIndent(),
                ).use {
                    it.setString(1, UUID.randomUUID().toString())
                    it.setString(2, todayOrderId)
                    it.setString(3, nowIso())
                    it.executeUpdate()
                }
            }
            val repository = OrderRepository(database)
            repository.statistics(1).let {
                assertEquals(1, it.completedOrderCount)
                assertEquals(100, it.productSalesCents)
                assertEquals(50, it.refundCents)
            }
            repository.statistics(7).let {
                assertEquals(2, it.completedOrderCount)
                assertEquals(300, it.productSalesCents)
                assertEquals(50, it.refundCents)
            }
            repository.statistics(30).let {
                assertEquals(3, it.completedOrderCount)
                assertEquals(600, it.productSalesCents)
                assertEquals(50, it.refundCents)
            }
        } finally {
            config.dataDir.deleteRecursively()
        }
    }

    private fun insertCompletedOrder(
        connection: java.sql.Connection,
        customerId: String,
        subtotal: Long,
        confirmedAt: Instant,
    ) {
        connection.prepareStatement(
            """
            INSERT INTO orders(
                id, order_no, customer_id, client_order_id,
                customer_name_snapshot, customer_phone_snapshot,
                items_subtotal_cents, delivery_fee_cents, total_cents,
                actual_paid_cents, status, version, recipient, phone, address,
                expected_delivery_time, created_at, confirmed_at
            ) VALUES (?, ?, ?, ?, '统计客户', '13900000000', ?, 0, ?, ?,
                'COMPLETED', 0, '统计客户', '13900000000', '测试地址',
                '今天', ?, ?)
            """.trimIndent(),
        ).use {
            val id = UUID.randomUUID().toString()
            it.setString(1, id)
            it.setString(2, "STAT-${id.take(12)}")
            it.setString(3, customerId)
            it.setString(4, "stats-${UUID.randomUUID()}")
            it.setLong(5, subtotal)
            it.setLong(6, subtotal)
            it.setLong(7, subtotal)
            it.setString(8, confirmedAt.minus(1, ChronoUnit.HOURS).toString())
            it.setString(9, confirmedAt.toString())
            it.executeUpdate()
        }
    }
}
