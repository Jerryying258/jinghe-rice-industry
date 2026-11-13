@file:OptIn(kotlin.io.path.ExperimentalPathApi::class)

package com.jinghe.rice.server

import java.nio.file.Files
import java.sql.DriverManager
import kotlin.io.path.deleteRecursively
import kotlin.test.Test
import kotlin.test.assertTrue

class DatabaseMigrationTest {
    @Test
    fun `existing database receives merchant night settings and refund operator columns`() {
        val config = AppConfig(
            dataDir = Files.createTempDirectory("jinghe-migration-test-"),
            port = 0,
            seedDemoData = false,
        )
        config.prepare()
        DriverManager.getConnection("jdbc:sqlite:${config.databasePath}").use { connection ->
            connection.createStatement().use { statement ->
                statement.execute(
                    """
                    CREATE TABLE merchant_user(
                        id TEXT PRIMARY KEY,
                        username TEXT NOT NULL UNIQUE,
                        password_hash TEXT NOT NULL,
                        payment_qr_path TEXT,
                        minimum_order_cents INTEGER NOT NULL DEFAULT 5000,
                        delivery_fee_cents INTEGER NOT NULL DEFAULT 500,
                        created_at TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
                statement.execute(
                    """
                    CREATE TABLE refund_record(
                        id TEXT PRIMARY KEY,
                        order_id TEXT NOT NULL UNIQUE,
                        amount_cents INTEGER NOT NULL,
                        reason TEXT NOT NULL,
                        created_at TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }
        try {
            val database = Database(config)
            database.initialize()
            database.connection().use { connection ->
                val merchantColumns = tableColumns(connection, "merchant_user")
                assertTrue("night_start_hour" in merchantColumns)
                assertTrue("night_end_hour" in merchantColumns)
                assertTrue("operator_id" in tableColumns(connection, "refund_record"))
            }
        } finally {
            config.dataDir.deleteRecursively()
        }
    }

    private fun tableColumns(connection: java.sql.Connection, table: String): Set<String> =
        connection.createStatement().use { statement ->
            statement.executeQuery("PRAGMA table_info($table)").use { rows ->
                buildSet {
                    while (rows.next()) add(rows.getString("name"))
                }
            }
        }
}
