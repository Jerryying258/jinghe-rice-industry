@file:OptIn(kotlin.io.path.ExperimentalPathApi::class)

package com.jinghe.rice.server

import java.nio.file.Files
import java.util.zip.ZipFile
import kotlin.io.path.deleteRecursively
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BackupServiceTest {
    @Test
    fun `backup contains database product images and payment qr`() {
        val config = AppConfig(
            dataDir = Files.createTempDirectory("jinghe-backup-test-"),
            port = 0,
            seedDemoData = false,
        )
        val database = Database(config)
        database.initialize()
        try {
            database.createMerchant(PasswordSecurity.hash("StrongPass88"))
            database.connection().use { connection ->
                connection.prepareStatement(
                    "UPDATE merchant_user SET payment_qr_path = 'payment/qr-test.png'",
                ).use { it.executeUpdate() }
            }
            val productImage = config.imageDir.resolve("products/product-test.jpg")
            val paymentQr = config.imageDir.resolve("payment/qr-test.png")
            Files.createDirectories(productImage.parent)
            Files.createDirectories(paymentQr.parent)
            Files.write(productImage, byteArrayOf(1, 2, 3))
            Files.write(paymentQr, byteArrayOf(4, 5, 6))

            val service = BackupService(config, database)
            val status = service.createBackup()
            assertTrue(status.databaseIncluded)
            assertTrue(status.imagesIncluded)
            assertTrue(status.paymentQrIncluded)
            val backup = config.backupDir.resolve(status.fileName)
            ZipFile(backup.toFile()).use { zip ->
                val entries = zip.entries().asSequence().map { it.name }.toSet()
                assertTrue("database/jinghe.db" in entries)
                assertTrue("images/products/product-test.jpg" in entries)
                assertTrue("payment/qr-test.png" in entries)
            }
            assertEquals(status.fileName, service.latest()?.fileName)
        } finally {
            config.dataDir.deleteRecursively()
        }
    }
}
