package com.jinghe.rice.server

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.absolute

data class AppConfig(
    val dataDir: Path,
    val port: Int,
    val seedDemoData: Boolean,
) {
    val databasePath: Path get() = dataDir.resolve("jinghe.db")
    val imageDir: Path get() = dataDir.resolve("images")
    val backupDir: Path get() = dataDir.resolve("backups")

    fun prepare() {
        Files.createDirectories(dataDir)
        Files.createDirectories(imageDir)
        Files.createDirectories(backupDir)
    }

    companion object {
        fun fromEnvironment(): AppConfig {
            val dataDir = System.getenv("JINGHE_DATA_DIR")
                ?.takeIf { it.isNotBlank() }
                ?.let(Path::of)
                ?: Path.of("runtime-data").absolute()
            return AppConfig(
                dataDir = dataDir,
                port = System.getenv("PORT")?.toIntOrNull() ?: 8080,
                seedDemoData = System.getenv("JINGHE_SEED_DEMO")?.toBooleanStrictOrNull() ?: true,
            )
        }
    }
}
