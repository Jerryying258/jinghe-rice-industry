package com.jinghe.rice.server

import com.jinghe.rice.shared.model.BackupStatusDto
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.extension
import kotlin.io.path.name

class BackupService(
    private val config: AppConfig,
    private val database: Database,
) {
    fun createBackup(): BackupStatusDto {
        Files.createDirectories(config.backupDir)
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
            .withZone(ZoneId.of("Asia/Shanghai"))
            .format(Instant.now())
        val snapshot = Files.createTempFile("jinghe-db-", ".sqlite")
        val zipPath = config.backupDir.resolve("jinghe-backup-$stamp.zip")
        try {
            database.connection().use { connection ->
                val escaped = snapshot.toAbsolutePath().toString().replace("'", "''")
                connection.createStatement().use { it.execute("VACUUM INTO '$escaped'") }
            }
            ZipOutputStream(Files.newOutputStream(zipPath)).use { zip ->
                Files.newInputStream(snapshot).use { input ->
                    zip.putNextEntry(ZipEntry("database/jinghe.db"))
                    input.copyTo(zip)
                    zip.closeEntry()
                }
                if (Files.isDirectory(config.imageDir)) {
                    Files.walk(config.imageDir).use { paths ->
                        paths.filter(Files::isRegularFile).forEach { file ->
                            val relative = config.imageDir.relativize(file).toString().replace('\\', '/')
                            val entryName = when {
                                relative.startsWith("payment/") -> "payment/$relative"
                                else -> "images/$relative"
                            }
                            zip.putNextEntry(ZipEntry(entryName))
                            Files.newInputStream(file).use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                }
            }
            pruneOldBackups()
            return BackupStatusDto(
                databaseIncluded = true,
                imagesIncluded = Files.isDirectory(config.imageDir),
                paymentQrIncluded = hasPaymentQr(),
                createdAt = Instant.ofEpochMilli(Files.getLastModifiedTime(zipPath).toMillis()).toString(),
                fileName = zipPath.name,
            )
        } finally {
            Files.deleteIfExists(snapshot)
        }
    }

    fun latest(): BackupStatusDto? {
        if (!Files.isDirectory(config.backupDir)) return null
        val latest = Files.list(config.backupDir).use { paths ->
            paths.filter { it.extension == "zip" && it.name.startsWith("jinghe-backup-") }
                .max(compareBy { Files.getLastModifiedTime(it) })
                .orElse(null)
        } ?: return null
        return BackupStatusDto(
            databaseIncluded = true,
            imagesIncluded = Files.isDirectory(config.imageDir),
            paymentQrIncluded = hasPaymentQr(),
            createdAt = Instant.ofEpochMilli(Files.getLastModifiedTime(latest).toMillis()).toString(),
            fileName = latest.name,
        )
    }

    private fun hasPaymentQr(): Boolean = database.connection().use { connection ->
        connection.prepareStatement(
            "SELECT payment_qr_path FROM merchant_user WHERE payment_qr_path IS NOT NULL LIMIT 1",
        ).use {
            it.executeQuery().use { rs -> rs.next() }
        }
    }

    private fun pruneOldBackups() {
        val cutoff = Instant.now().minusSeconds(7 * 24 * 3600)
        Files.list(config.backupDir).use { paths ->
            paths.filter { path ->
                Files.isRegularFile(path) &&
                    path.extension == "zip" &&
                    Files.getLastModifiedTime(path).toInstant().isBefore(cutoff)
            }.forEach(Files::deleteIfExists)
        }
    }
}
