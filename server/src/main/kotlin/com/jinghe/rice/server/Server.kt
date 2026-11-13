@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package com.jinghe.rice.server

import com.jinghe.rice.shared.model.ApiError
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.callloging.CallLogging
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.compression.Compression
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

private val logger = LoggerFactory.getLogger("JingheServer")

fun main(args: Array<String>) {
    val config = AppConfig.fromEnvironment()
    config.prepare()
    val database = Database(config)
    database.initialize()
    if (args.firstOrNull() == "reset-password") {
        val password = System.getenv("JINGHE_NEW_PASSWORD").orEmpty()
        val validation = com.jinghe.rice.shared.model.Validation.password(password)
        if (!validation.valid) {
            error("JINGHE_NEW_PASSWORD 无效：${validation.message}")
        }
        val merchant = database.findMerchantByUsername("boss")
            ?: error("商户账号尚未初始化")
        database.updateMerchantPassword(merchant.first.id, PasswordSecurity.hash(password))
        database.revokeSessionsForSubject(merchant.first.id)
        println("商户密码已重置。")
        return
    }
    embeddedServer(Netty, port = config.port, host = "0.0.0.0") {
        module(config, database)
    }.start(wait = true)
}

fun Application.module(
    config: AppConfig = AppConfig.fromEnvironment(),
    database: Database? = null,
    startBackgroundJobs: Boolean = true,
) {
    val activeDatabase = database ?: Database(config).also { it.initialize() }
    val catalog = CatalogRepository(activeDatabase)
    val addresses = AddressRepository(activeDatabase)
    val orders = OrderRepository(activeDatabase)
    val images = ImageStorage(config)
    val backups = BackupService(config, activeDatabase)

    install(ContentNegotiation) {
        json(
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
                explicitNulls = false
            },
        )
    }
    install(CallLogging)
    install(Compression)
    install(StatusPages) {
        exception<BusinessException> { call, error ->
            call.respond(error.status, ApiError(error.code, error.message))
        }
        exception<SerializationException> { call, error ->
            call.respond(
                HttpStatusCode.BadRequest,
                ApiError("INVALID_JSON", error.message ?: "请求数据格式错误"),
            )
        }
        exception<ContentTransformationException> { call, error ->
            call.respond(
                HttpStatusCode.BadRequest,
                ApiError("INVALID_JSON", error.message ?: "请求数据格式错误"),
            )
        }
        exception<BadRequestException> { call, error ->
            call.respond(
                HttpStatusCode.BadRequest,
                ApiError("BAD_REQUEST", error.message ?: "请求数据格式错误"),
            )
        }
        exception<Throwable> { call, error ->
            logger.error("Unhandled request error", error)
            call.respond(
                HttpStatusCode.InternalServerError,
                ApiError("INTERNAL_ERROR", "服务暂时不可用，请稍后重试"),
            )
        }
    }
    configureRoutes(activeDatabase, catalog, addresses, orders, images, backups)
    if (startBackgroundJobs) {
        launchBackgroundJobs(orders, backups)
    }
}

private fun Application.launchBackgroundJobs(
    orders: OrderRepository,
    backups: BackupService,
) {
    launch(Dispatchers.IO) {
        while (isActive) {
            runCatching { orders.runScheduledRules() }
                .onFailure { logger.error("Scheduled order rules failed", it) }
            delay(60_000)
        }
    }
    launch(Dispatchers.IO) {
        var lastBackupDay = backups.latest()?.createdAt
            ?.let { runCatching { Instant.parse(it).atZone(ZoneId.of("Asia/Shanghai")).toLocalDate().toString() }.getOrNull() }
            .orEmpty()
        while (isActive) {
            val now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"))
            val day = now.toLocalDate().toString()
            if (now.toLocalTime().isAfter(LocalTime.of(0, 14)) && lastBackupDay != day) {
                runCatching { backups.createBackup() }
                    .onSuccess { lastBackupDay = day; logger.info("Backup created: ${it.fileName}") }
                    .onFailure { logger.error("Scheduled backup failed", it) }
            }
            delay(60_000)
        }
    }
}
