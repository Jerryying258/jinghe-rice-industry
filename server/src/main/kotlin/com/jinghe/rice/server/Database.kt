package com.jinghe.rice.server

import com.jinghe.rice.shared.model.CustomerProfile
import com.jinghe.rice.shared.model.ListingState
import com.jinghe.rice.shared.model.MerchantProfile
import com.jinghe.rice.shared.model.UserRole
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.time.Instant
import java.util.UUID

class Database(private val config: AppConfig) {
    fun connection(): Connection {
        val connection = DriverManager.getConnection("jdbc:sqlite:${config.databasePath}")
        connection.createStatement().use {
            it.execute("PRAGMA foreign_keys = ON")
            it.execute("PRAGMA busy_timeout = 5000")
        }
        return connection
    }

    fun initialize() {
        config.prepare()
        connection().use { connection ->
            connection.createStatement().use { statement ->
                statement.execute("PRAGMA journal_mode = WAL")
                statement.execute("PRAGMA synchronous = NORMAL")
                SCHEMA.forEach(statement::executeUpdate)
            }
            migrate(connection)
            if (config.seedDemoData) {
                seedDemoData(connection)
            }
        }
    }

    fun <T> transaction(block: (Connection) -> T): T = connection().use { connection ->
        connection.autoCommit = false
        try {
            val result = block(connection)
            connection.commit()
            result
        } catch (error: Throwable) {
            connection.rollback()
            throw error
        } finally {
            connection.autoCommit = true
        }
    }

    fun merchantConfigured(): Boolean = connection().use { connection ->
        connection.prepareStatement("SELECT COUNT(*) FROM merchant_user").use { statement ->
            statement.executeQuery().use { it.next(); it.getInt(1) > 0 }
        }
    }

    fun createMerchant(passwordHash: String): MerchantProfile = transaction { connection ->
        val count = connection.scalarInt(
            connection.prepareStatement("SELECT COUNT(*) FROM merchant_user"),
        )
        if (count > 0) throw BusinessException("ALREADY_CONFIGURED", "商户密码已设置")
        val id = UUID.randomUUID().toString()
        connection.prepareStatement(
            """
            INSERT INTO merchant_user(
                id, username, password_hash, minimum_order_cents, delivery_fee_cents, created_at
            ) VALUES (?, 'boss', ?, 5000, 500, ?)
            """.trimIndent(),
        ).use {
            it.setString(1, id)
            it.setString(2, passwordHash)
            it.setString(3, nowIso())
            it.executeUpdate()
        }
        MerchantProfile(id, "boss")
    }

    fun findMerchantByUsername(username: String): Pair<MerchantProfile, String>? =
        connection().use { connection ->
            connection.prepareStatement(
                "SELECT id, username, password_hash FROM merchant_user WHERE username = ? LIMIT 1",
            ).use {
                it.setString(1, username)
                it.executeQuery().use { rs ->
                    if (!rs.next()) null
                    else Pair(
                        MerchantProfile(rs.getString("id"), rs.getString("username")),
                        rs.getString("password_hash"),
                    )
                }
            }
        }

    fun updateMerchantPassword(merchantId: String, passwordHash: String) {
        connection().use { connection ->
            connection.prepareStatement(
                "UPDATE merchant_user SET password_hash = ? WHERE id = ?",
            ).use {
                it.setString(1, passwordHash)
                it.setString(2, merchantId)
                if (it.executeUpdate() != 1) throw notFound("商户账号不存在")
            }
        }
    }

    fun revokeSessionsForSubject(subjectId: String) {
        connection().use { connection ->
            connection.prepareStatement(
                "UPDATE session SET revoked = 1 WHERE subject_id = ?",
            ).use {
                it.setString(1, subjectId)
                it.executeUpdate()
            }
        }
    }

    fun upsertCustomer(name: String, phone: String): CustomerProfile = transaction { connection ->
        val existingId = connection.prepareStatement(
            "SELECT id FROM customer WHERE phone = ? LIMIT 1",
        ).use {
            it.setString(1, phone)
            it.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        }
        val id = existingId ?: UUID.randomUUID().toString()
        if (existingId == null) {
            connection.prepareStatement(
                """
                INSERT INTO customer(id, name, phone, status, registered_at)
                VALUES (?, ?, ?, 'ACTIVE', ?)
                """.trimIndent(),
            ).use {
                it.setString(1, id)
                it.setString(2, name)
                it.setString(3, phone)
                it.setString(4, nowIso())
                it.executeUpdate()
            }
        } else {
            connection.prepareStatement(
                """
                UPDATE customer
                SET name = ?, status = 'ACTIVE', deleted_at = NULL
                WHERE id = ?
                """.trimIndent(),
            ).use {
                it.setString(1, name)
                it.setString(2, id)
                it.executeUpdate()
            }
        }
        CustomerProfile(id, name, phone)
    }

    fun createSession(role: UserRole, subjectId: String, rawToken: String) {
        connection().use { connection ->
            connection.prepareStatement(
                """
                INSERT INTO session(token_hash, role, subject_id, created_at, expires_at, revoked)
                VALUES (?, ?, ?, ?, ?, 0)
                """.trimIndent(),
            ).use {
                it.setString(1, SessionTokens.digest(rawToken))
                it.setString(2, role.name)
                it.setString(3, subjectId)
                it.setString(4, nowIso())
                it.setString(5, SessionTokens.expiresAt())
                it.executeUpdate()
            }
        }
    }

    fun resolveSession(rawToken: String): SessionUser? = connection().use { connection ->
        connection.prepareStatement(
            """
            SELECT role, subject_id,
                CASE WHEN role = 'CUSTOMER'
                    THEN (SELECT phone FROM customer WHERE id = session.subject_id)
                    ELSE (SELECT username FROM merchant_user WHERE id = session.subject_id)
                END AS display_name
            FROM session
            WHERE token_hash = ? AND revoked = 0 AND expires_at > ?
            LIMIT 1
            """.trimIndent(),
        ).use {
            it.setString(1, SessionTokens.digest(rawToken))
            it.setString(2, nowIso())
            it.executeQuery().use { rs ->
                if (!rs.next()) null
                else SessionUser(
                    role = UserRole.valueOf(rs.getString("role")),
                    subjectId = rs.getString("subject_id"),
                    username = rs.getString("display_name") ?: "",
                )
            }
        }
    }

    fun revokeSession(rawToken: String) {
        connection().use { connection ->
            connection.prepareStatement("UPDATE session SET revoked = 1 WHERE token_hash = ?").use {
                it.setString(1, SessionTokens.digest(rawToken))
                it.executeUpdate()
            }
        }
    }

    fun customerProfile(customerId: String): CustomerProfile = connection().use { connection ->
        connection.prepareStatement(
            "SELECT id, name, phone FROM customer WHERE id = ? AND status = 'ACTIVE'",
        ).use {
            it.setString(1, customerId)
            it.executeQuery().use { rs ->
                if (!rs.next()) throw notFound("客户账号不存在")
                CustomerProfile(rs.getString("id"), rs.getString("name"), rs.getString("phone"))
            }
        }
    }

    private fun seedDemoData(connection: Connection) {
        val categoryCount = connection.scalarInt(
            connection.prepareStatement("SELECT COUNT(*) FROM category"),
        )
        if (categoryCount > 0) return
        val categories = listOf(
            "稻米" to 0,
            "杂粮" to 1,
            "米礼" to 2,
        )
        val categoryIds = categories.associate { (name, order) ->
            val id = UUID.randomUUID().toString()
            connection.prepareStatement(
                "INSERT INTO category(id, name, sort_order, created_at) VALUES (?, ?, ?, ?)",
            ).use {
                it.setString(1, id)
                it.setString(2, name)
                it.setInt(3, order)
                it.setString(4, nowIso())
                it.executeUpdate()
            }
            name to id
        }
        seedProduct(
            connection, "东北珍珠香米", categoryIds.getValue("稻米"),
            "新米清香，米粒圆润，适合日常焖饭。", "黑龙江五常", "12 个月", "阴凉干燥处密封保存",
            listOf(
                SeedSku("珍珠香米", 5.0, 4990, 36),
                SeedSku("珍珠香米", 10.0, 9490, 22),
                SeedSku("珍珠香米", 25.0, 22800, 8),
            ),
        )
        seedProduct(
            connection, "当季长粒籼米", categoryIds.getValue("稻米"),
            "粒形修长，口感松散，适合炒饭与煲仔饭。", "江西鄱阳", "10 个月", "避光、防潮保存",
            listOf(
                SeedSku("长粒籼米", 5.0, 4590, 30),
                SeedSku("长粒籼米", 10.0, 8690, 18),
            ),
        )
        seedProduct(
            connection, "五色杂粮组合", categoryIds.getValue("杂粮"),
            "黑米、糙米、高粱米、燕麦米与红豆组合，一袋多样。", "吉林", "8 个月", "冷藏或阴凉干燥处保存",
            listOf(
                SeedSku("五色杂粮", 2.5, 3590, 15),
                SeedSku("五色杂粮", 5.0, 6590, 12),
            ),
        )
        seedProduct(
            connection, "京禾新米礼袋", categoryIds.getValue("米礼"),
            "简约稻绿礼袋，适合节庆与日常走访。", "东北", "10 个月", "阴凉干燥处保存",
            listOf(
                SeedSku("礼袋香米", 5.0, 6990, 10),
            ),
        )
    }

    private fun seedProduct(
        connection: Connection,
        name: String,
        categoryId: String,
        description: String,
        origin: String,
        shelfLife: String,
        storage: String,
        skus: List<SeedSku>,
    ) {
        val spuId = UUID.randomUUID().toString()
        connection.prepareStatement(
            """
            INSERT INTO spu(
                id, name, description, origin, shelf_life, storage, category_id,
                archived, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, ?)
            """.trimIndent(),
        ).use {
            it.setString(1, spuId)
            it.setString(2, name)
            it.setString(3, description)
            it.setString(4, origin)
            it.setString(5, shelfLife)
            it.setString(6, storage)
            it.setString(7, categoryId)
            it.setString(8, nowIso())
            it.setString(9, nowIso())
            it.executeUpdate()
        }
        skus.forEach { sku ->
            connection.prepareStatement(
                """
                INSERT INTO sku(
                    id, spu_id, variety, weight_kg, price_cents, stock,
                    listing_state, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
            ).use {
                it.setString(1, UUID.randomUUID().toString())
                it.setString(2, spuId)
                it.setString(3, sku.variety)
                it.setDouble(4, sku.weightKg)
                it.setLong(5, sku.priceCents)
                it.setInt(6, sku.stock)
                it.setString(7, ListingState.ON_SALE.name)
                it.setString(8, nowIso())
                it.setString(9, nowIso())
                it.executeUpdate()
            }
        }
    }

    private data class SeedSku(
        val variety: String,
        val weightKg: Double,
        val priceCents: Long,
        val stock: Int,
    )

    private fun migrate(connection: Connection) {
        addColumnIfMissing(
            connection,
            table = "merchant_user",
            column = "night_start_hour",
            definition = "INTEGER NOT NULL DEFAULT 22",
        )
        addColumnIfMissing(
            connection,
            table = "merchant_user",
            column = "night_end_hour",
            definition = "INTEGER NOT NULL DEFAULT 6",
        )
        addColumnIfMissing(
            connection,
            table = "refund_record",
            column = "operator_id",
            definition = "TEXT REFERENCES merchant_user(id)",
        )
    }

    private fun addColumnIfMissing(
        connection: Connection,
        table: String,
        column: String,
        definition: String,
    ) {
        val exists = connection.createStatement().use { statement ->
            statement.executeQuery("PRAGMA table_info($table)").use { rows ->
                var found = false
                while (rows.next()) {
                    if (rows.getString("name") == column) {
                        found = true
                        break
                    }
                }
                found
            }
        }
        if (!exists) {
            connection.createStatement().use {
                it.executeUpdate("ALTER TABLE $table ADD COLUMN $column $definition")
            }
        }
    }

    companion object {
        private val SCHEMA = listOf(
            """
            CREATE TABLE IF NOT EXISTS merchant_user(
                id TEXT PRIMARY KEY,
                username TEXT NOT NULL UNIQUE,
                password_hash TEXT NOT NULL,
                payment_qr_path TEXT,
                minimum_order_cents INTEGER NOT NULL DEFAULT 5000,
                delivery_fee_cents INTEGER NOT NULL DEFAULT 500,
                night_start_hour INTEGER NOT NULL DEFAULT 22,
                night_end_hour INTEGER NOT NULL DEFAULT 6,
                created_at TEXT NOT NULL
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS customer(
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                phone TEXT NOT NULL UNIQUE,
                status TEXT NOT NULL,
                registered_at TEXT NOT NULL,
                deleted_at TEXT
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS customer_address(
                id TEXT PRIMARY KEY,
                customer_id TEXT NOT NULL REFERENCES customer(id) ON DELETE CASCADE,
                recipient TEXT NOT NULL,
                phone TEXT NOT NULL,
                detail TEXT NOT NULL,
                is_default INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL,
                updated_at TEXT NOT NULL
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS category(
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL UNIQUE,
                sort_order INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS spu(
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                description TEXT NOT NULL,
                origin TEXT NOT NULL,
                shelf_life TEXT NOT NULL,
                storage TEXT NOT NULL,
                category_id TEXT REFERENCES category(id) ON DELETE SET NULL,
                archived INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL,
                updated_at TEXT NOT NULL
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS spu_image(
                id TEXT PRIMARY KEY,
                spu_id TEXT NOT NULL REFERENCES spu(id) ON DELETE CASCADE,
                relative_path TEXT NOT NULL,
                sort_order INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS sku(
                id TEXT PRIMARY KEY,
                spu_id TEXT NOT NULL REFERENCES spu(id) ON DELETE CASCADE,
                variety TEXT NOT NULL,
                weight_kg REAL NOT NULL,
                price_cents INTEGER NOT NULL,
                stock INTEGER NOT NULL,
                listing_state TEXT NOT NULL,
                off_shelf_reason TEXT,
                created_at TEXT NOT NULL,
                updated_at TEXT NOT NULL
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS orders(
                id TEXT PRIMARY KEY,
                order_no TEXT NOT NULL UNIQUE,
                customer_id TEXT NOT NULL REFERENCES customer(id),
                client_order_id TEXT NOT NULL,
                customer_name_snapshot TEXT NOT NULL,
                customer_phone_snapshot TEXT NOT NULL,
                items_subtotal_cents INTEGER NOT NULL,
                delivery_fee_cents INTEGER NOT NULL,
                total_cents INTEGER NOT NULL,
                actual_paid_cents INTEGER,
                status TEXT NOT NULL,
                version INTEGER NOT NULL DEFAULT 0,
                abnormal INTEGER NOT NULL DEFAULT 0,
                refunded INTEGER NOT NULL DEFAULT 0,
                refunded_amount_cents INTEGER NOT NULL DEFAULT 0,
                cancel_reason TEXT,
                recipient TEXT NOT NULL,
                phone TEXT NOT NULL,
                address TEXT NOT NULL,
                expected_delivery_time TEXT NOT NULL,
                created_at TEXT NOT NULL,
                accepted_at TEXT,
                payment_declared_at TEXT,
                confirmed_at TEXT,
                cancelled_at TEXT,
                UNIQUE(customer_id, client_order_id)
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS order_item(
                id TEXT PRIMARY KEY,
                order_id TEXT NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
                spu_id TEXT NOT NULL,
                sku_id TEXT NOT NULL,
                spu_name_snapshot TEXT NOT NULL,
                variety_snapshot TEXT NOT NULL,
                weight_kg_snapshot REAL NOT NULL,
                unit_price_cents INTEGER NOT NULL,
                quantity INTEGER NOT NULL,
                subtotal_cents INTEGER NOT NULL
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS cancel_request(
                id TEXT PRIMARY KEY,
                order_id TEXT NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
                reason TEXT NOT NULL,
                status TEXT NOT NULL,
                merchant_note TEXT NOT NULL DEFAULT '',
                created_at TEXT NOT NULL,
                handled_at TEXT
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS refund_record(
                id TEXT PRIMARY KEY,
                order_id TEXT NOT NULL UNIQUE REFERENCES orders(id) ON DELETE CASCADE,
                amount_cents INTEGER NOT NULL,
                reason TEXT NOT NULL,
                operator_id TEXT REFERENCES merchant_user(id),
                created_at TEXT NOT NULL
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS order_event(
                id TEXT PRIMARY KEY,
                order_id TEXT NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
                event_type TEXT NOT NULL,
                description TEXT NOT NULL,
                created_at TEXT NOT NULL
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS stock_reservation(
                id TEXT PRIMARY KEY,
                order_id TEXT NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
                sku_id TEXT NOT NULL,
                quantity INTEGER NOT NULL,
                reserved_at TEXT NOT NULL,
                released_at TEXT
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS payment_reminder(
                order_id TEXT PRIMARY KEY REFERENCES orders(id) ON DELETE CASCADE,
                declared_at TEXT NOT NULL,
                last_reminder_at TEXT,
                abnormal_at TEXT
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS session(
                token_hash TEXT PRIMARY KEY,
                role TEXT NOT NULL,
                subject_id TEXT NOT NULL,
                created_at TEXT NOT NULL,
                expires_at TEXT NOT NULL,
                revoked INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS idx_order_customer ON orders(customer_id, created_at DESC)",
            "CREATE INDEX IF NOT EXISTS idx_order_status ON orders(status, created_at DESC)",
            "CREATE INDEX IF NOT EXISTS idx_sku_spu ON sku(spu_id)",
            "CREATE INDEX IF NOT EXISTS idx_address_customer ON customer_address(customer_id)",
            "CREATE INDEX IF NOT EXISTS idx_session_subject ON session(subject_id, revoked)",
        )
    }
}

fun Connection.scalarInt(statement: PreparedStatement): Int =
    statement.use { it.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 } }

fun ResultSet.boolean(column: String): Boolean = getInt(column) != 0
