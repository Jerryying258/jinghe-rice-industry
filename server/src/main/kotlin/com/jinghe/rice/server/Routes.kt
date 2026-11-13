package com.jinghe.rice.server

import com.jinghe.rice.shared.model.ActionResponse
import com.jinghe.rice.shared.model.AddressUpsertRequest
import com.jinghe.rice.shared.model.AuthResponse
import com.jinghe.rice.shared.model.BootstrapStatus
import com.jinghe.rice.shared.model.BulkListingRequest
import com.jinghe.rice.shared.model.CancelByCustomerRequest
import com.jinghe.rice.shared.model.CancelDecisionRequest
import com.jinghe.rice.shared.model.CategoryUpsertRequest
import com.jinghe.rice.shared.model.ChangePasswordRequest
import com.jinghe.rice.shared.model.CreateOrderRequest
import com.jinghe.rice.shared.model.CustomerLoginRequest
import com.jinghe.rice.shared.model.ListingChangeRequest
import com.jinghe.rice.shared.model.MerchantLoginRequest
import com.jinghe.rice.shared.model.MerchantSetupRequest
import com.jinghe.rice.shared.model.OrderStatus
import com.jinghe.rice.shared.model.ProductUpsertRequest
import com.jinghe.rice.shared.model.RefundRequest
import com.jinghe.rice.shared.model.StoreConfigUpdateRequest
import com.jinghe.rice.shared.model.UpdateDeliveryRequest
import com.jinghe.rice.shared.model.UserRole
import com.jinghe.rice.shared.model.Validation
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.request.receiveMultipart
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.response.respondFile
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.utils.io.core.readBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

fun Application.configureRoutes(
    database: Database,
    catalog: CatalogRepository,
    addresses: AddressRepository,
    orders: OrderRepository,
    images: ImageStorage,
    backups: BackupService,
) {
    routing {
        get("/health") {
            call.respond(mapOf("status" to "ok", "time" to nowIso()))
        }
        get("/media/{path...}") {
            val path = call.parameters.getAll("path")?.joinToString("/") ?: throw notFound("图片不存在")
            call.respondFile(images.resolve(path).toFile())
        }

        route("/api") {
            get("/bootstrap") {
                call.respond(BootstrapStatus(database.merchantConfigured()))
            }
            post("/setup/merchant") {
                val request = call.receive<MerchantSetupRequest>()
                val validation = Validation.password(request.password)
                if (!validation.valid) throw BusinessException("INVALID_PASSWORD", validation.message)
                if (database.merchantConfigured()) throw BusinessException("ALREADY_CONFIGURED", "商户密码已设置")
                val merchant = database.createMerchant(PasswordSecurity.hash(request.password))
                val token = SessionTokens.newToken()
                database.createSession(UserRole.MERCHANT, merchant.id, token)
                call.respond(
                    HttpStatusCode.Created,
                    AuthResponse(token = token, role = UserRole.MERCHANT, merchant = merchant),
                )
            }
            post("/auth/customer") {
                val request = call.receive<CustomerLoginRequest>()
                val nameValidation = Validation.name(request.name)
                if (!nameValidation.valid) throw BusinessException("INVALID_NAME", nameValidation.message)
                val phoneValidation = Validation.phone(request.phone)
                if (!phoneValidation.valid) throw BusinessException("INVALID_PHONE", phoneValidation.message)
                val customer = database.upsertCustomer(request.name.trim(), request.phone.trim())
                val token = SessionTokens.newToken()
                database.createSession(UserRole.CUSTOMER, customer.id, token)
                call.respond(AuthResponse(token, UserRole.CUSTOMER, customer = customer))
            }
            post("/auth/merchant") {
                val request = call.receive<MerchantLoginRequest>()
                val found = database.findMerchantByUsername(request.username.trim()) ?: throw BusinessException(
                    "INVALID_CREDENTIALS", "账号或密码错误", HttpStatusCode.Unauthorized,
                )
                if (!PasswordSecurity.verify(request.password, found.second)) {
                    throw BusinessException("INVALID_CREDENTIALS", "账号或密码错误", HttpStatusCode.Unauthorized)
                }
                val token = SessionTokens.newToken()
                database.createSession(UserRole.MERCHANT, found.first.id, token)
                call.respond(AuthResponse(token, UserRole.MERCHANT, merchant = found.first))
            }
            post("/logout") {
                database.revokeSession(call.requireToken())
                call.respond(ActionResponse(message = "已退出登录"))
            }

            route("/customer") {
                get("/categories") {
                    call.requireRole(database, UserRole.CUSTOMER)
                    call.respond(catalog.categories())
                }
                get("/products") {
                    call.requireRole(database, UserRole.CUSTOMER)
                    call.respond(catalog.products(customerVisibleOnly = true))
                }
                get("/products/{id}") {
                    call.requireRole(database, UserRole.CUSTOMER)
                    call.respond(catalog.product(call.pathId(), customerVisibleOnly = true))
                }
                get("/store-config") {
                    call.requireRole(database, UserRole.CUSTOMER)
                    call.respond(catalog.storeConfig())
                }
                get("/addresses") {
                    val user = call.requireRole(database, UserRole.CUSTOMER)
                    call.respond(addresses.list(user.subjectId))
                }
                post("/addresses") {
                    val user = call.requireRole(database, UserRole.CUSTOMER)
                    call.respond(HttpStatusCode.Created, addresses.create(user.subjectId, call.receive()))
                }
                put("/addresses/{id}") {
                    val user = call.requireRole(database, UserRole.CUSTOMER)
                    call.respond(
                        addresses.update(
                            user.subjectId,
                            call.pathId(),
                            call.receive<AddressUpsertRequest>(),
                        ),
                    )
                }
                delete("/addresses/{id}") {
                    val user = call.requireRole(database, UserRole.CUSTOMER)
                    addresses.delete(user.subjectId, call.pathId())
                    call.respond(ActionResponse())
                }
                get("/orders") {
                    val user = call.requireRole(database, UserRole.CUSTOMER)
                    call.respond(orders.customerOrders(user.subjectId))
                }
                post("/orders") {
                    val user = call.requireRole(database, UserRole.CUSTOMER)
                    call.respond(
                        HttpStatusCode.Created,
                        orders.create(user.subjectId, call.receive<CreateOrderRequest>()),
                    )
                }
                get("/orders/{id}") {
                    val user = call.requireRole(database, UserRole.CUSTOMER)
                    call.respond(orders.customerOrder(user.subjectId, call.pathId()))
                }
                patch("/orders/{id}/delivery") {
                    val user = call.requireRole(database, UserRole.CUSTOMER)
                    call.respond(
                        orders.updateDelivery(
                            user.subjectId,
                            call.pathId(),
                            call.receive<UpdateDeliveryRequest>(),
                        ),
                    )
                }
                post("/orders/{id}/cancel") {
                    val user = call.requireRole(database, UserRole.CUSTOMER)
                    call.respond(
                        orders.cancelByCustomer(
                            user.subjectId,
                            call.pathId(),
                            call.receive<CancelByCustomerRequest>(),
                        ),
                    )
                }
                post("/orders/{id}/cancel-request") {
                    val user = call.requireRole(database, UserRole.CUSTOMER)
                    call.respond(
                        orders.requestCancel(
                            user.subjectId,
                            call.pathId(),
                            call.receive<CancelByCustomerRequest>(),
                        ),
                    )
                }
                post("/orders/{id}/declare-payment") {
                    val user = call.requireRole(database, UserRole.CUSTOMER)
                    call.respond(orders.declarePayment(user.subjectId, call.pathId()))
                }
                delete("/account") {
                    val user = call.requireRole(database, UserRole.CUSTOMER)
                    orders.deleteCustomerAccount(user.subjectId)
                    call.respond(ActionResponse(message = "账号已注销，历史订单已匿名化"))
                }
            }

            route("/merchant") {
                get("/categories") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(catalog.categories())
                }
                post("/categories") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(HttpStatusCode.Created, catalog.createCategory(call.receive()))
                }
                put("/categories/{id}") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(catalog.updateCategory(call.pathId(), call.receive<CategoryUpsertRequest>()))
                }
                delete("/categories/{id}") {
                    call.requireRole(database, UserRole.MERCHANT)
                    catalog.deleteCategory(call.pathId())
                    call.respond(ActionResponse())
                }
                get("/products") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(catalog.products(customerVisibleOnly = false))
                }
                get("/products/{id}") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(catalog.product(call.pathId(), customerVisibleOnly = false))
                }
                post("/products") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(HttpStatusCode.Created, catalog.createProduct(call.receive()))
                }
                put("/products/{id}") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(catalog.updateProduct(call.pathId(), call.receive<ProductUpsertRequest>()))
                }
                delete("/products/{id}") {
                    call.requireRole(database, UserRole.MERCHANT)
                    catalog.archiveProduct(call.pathId())
                    call.respond(ActionResponse(message = "商品已归档，历史订单快照不受影响"))
                }
                post("/products/{id}/off-shelf") {
                    call.requireRole(database, UserRole.MERCHANT)
                    val request = call.receive<ListingChangeRequest>()
                    catalog.setListing(call.pathId(), false, request.reason)
                    call.respond(ActionResponse(message = "商品已手动下架"))
                }
                post("/products/{id}/on-shelf") {
                    call.requireRole(database, UserRole.MERCHANT)
                    catalog.setListing(call.pathId(), true, null)
                    call.respond(ActionResponse(message = "商品已上架"))
                }
                post("/products/bulk-listing") {
                    call.requireRole(database, UserRole.MERCHANT)
                    val request = call.receive<BulkListingRequest>()
                    catalog.bulkListing(request.productIds, request.onSale, request.reason)
                    call.respond(ActionResponse(message = "批量上下架已完成"))
                }
                post("/products/{id}/images") {
                    call.requireRole(database, UserRole.MERCHANT)
                    val bytes = call.receiveUploadedImage()
                    val path = images.saveProductImage(bytes)
                    call.respond(HttpStatusCode.Created, catalog.addImage(call.pathId(), path))
                }
                delete("/products/{id}/images/{imageId}") {
                    call.requireRole(database, UserRole.MERCHANT)
                    val productId = call.pathId()
                    val imageId = call.parameters["imageId"] ?: throw notFound("图片不存在")
                    images.delete(catalog.deleteImage(productId, imageId))
                    call.respond(ActionResponse())
                }
                get("/orders") {
                    call.requireRole(database, UserRole.MERCHANT)
                    val status = call.request.queryParameters["status"]?.let { raw ->
                        runCatching { OrderStatus.valueOf(raw) }.getOrElse {
                            throw BusinessException("INVALID_STATUS", "未知订单状态：$raw")
                        }
                    }
                    val abnormal = call.request.queryParameters["abnormal"]?.toBooleanStrictOrNull() ?: false
                    call.respond(orders.merchantOrders(status, abnormal))
                }
                get("/orders/{id}") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(orders.merchantOrder(call.pathId()))
                }
                post("/orders/{id}/accept") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(orders.accept(call.pathId()))
                }
                post("/orders/{id}/reject") {
                    call.requireRole(database, UserRole.MERCHANT)
                    val rawBody = call.receiveText()
                    val reason = rawBody.takeIf { it.isNotBlank() }
                        ?.let { Json.decodeFromString(CancelByCustomerRequest.serializer(), it).reason }
                        .orEmpty()
                    call.respond(orders.reject(call.pathId(), reason))
                }
                post("/orders/{id}/cancel") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(orders.cancelByMerchant(call.pathId()))
                }
                post("/orders/{id}/cancel-decision") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(
                        orders.decideCancelRequest(
                            call.pathId(),
                            call.receive<CancelDecisionRequest>(),
                        ),
                    )
                }
                post("/orders/{id}/confirm-payment") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(orders.confirmPayment(call.pathId()))
                }
                post("/orders/{id}/refund") {
                    val user = call.requireRole(database, UserRole.MERCHANT)
                    call.respond(
                        orders.refund(
                            call.pathId(),
                            call.receive<RefundRequest>(),
                            operatorId = user.subjectId,
                        ),
                    )
                }
                get("/statistics") {
                    call.requireRole(database, UserRole.MERCHANT)
                    val days = when (call.request.queryParameters["range"] ?: "TODAY") {
                        "TODAY" -> 1
                        "DAYS_7" -> 7
                        "DAYS_30" -> 30
                        else -> throw BusinessException("INVALID_RANGE", "统计范围只能是 TODAY、DAYS_7 或 DAYS_30")
                    }
                    call.respond(orders.statistics(days))
                }
                get("/store-config") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(catalog.storeConfig())
                }
                put("/store-config") {
                    call.requireRole(database, UserRole.MERCHANT)
                    val request = call.receive<StoreConfigUpdateRequest>()
                    catalog.updateStoreConfig(request.minimumOrderCents, request.deliveryFeeCents)
                    call.respond(catalog.storeConfig())
                }
                post("/payment-qr") {
                    call.requireRole(database, UserRole.MERCHANT)
                    val bytes = call.receiveUploadedImage()
                    val path = images.savePaymentQr(bytes)
                    val old = catalog.setPaymentQr(path)
                    images.delete(old)
                    call.respond(catalog.storeConfig())
                }
                post("/password") {
                    val user = call.requireRole(database, UserRole.MERCHANT)
                    val request = call.receive<ChangePasswordRequest>()
                    val validation = Validation.password(request.newPassword)
                    if (!validation.valid) throw BusinessException("INVALID_PASSWORD", validation.message)
                    val found = database.findMerchantByUsername(user.username) ?: throw unauthorized()
                    if (!PasswordSecurity.verify(request.currentPassword, found.second)) {
                        throw BusinessException("INVALID_PASSWORD", "当前密码不正确")
                    }
                    database.updateMerchantPassword(user.subjectId, PasswordSecurity.hash(request.newPassword))
                    call.respond(ActionResponse(message = "密码已更新，下次登录请使用新密码"))
                }
                get("/backups/latest") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(backups.latest() ?: throw notFound("尚未生成备份"))
                }
                post("/backups") {
                    call.requireRole(database, UserRole.MERCHANT)
                    call.respond(HttpStatusCode.Created, backups.createBackup())
                }
            }
        }
    }
}

private fun ApplicationCall.requireToken(): String {
    val header = request.headers["Authorization"] ?: throw unauthorized()
    if (!header.startsWith("Bearer ")) throw unauthorized()
    return header.removePrefix("Bearer ").trim().takeIf { it.isNotBlank() } ?: throw unauthorized()
}

private fun ApplicationCall.requireRole(database: Database, expected: UserRole): SessionUser {
    val user = database.resolveSession(requireToken()) ?: throw unauthorized()
    if (user.role != expected) throw unauthorized("当前账号无权访问此功能")
    return user
}

private fun ApplicationCall.pathId(): String =
    parameters["id"]?.takeIf { it.isNotBlank() } ?: throw notFound()

private suspend fun ApplicationCall.receiveUploadedImage(): ByteArray {
    var bytes: ByteArray? = null
    val multipart = receiveMultipart()
    multipart.forEachPart { part ->
        if (part is PartData.FileItem && bytes == null) {
            bytes = part.provider().readBytes()
        }
        part.dispose()
    }
    return bytes ?: throw BusinessException("IMAGE_REQUIRED", "请选择图片")
}
