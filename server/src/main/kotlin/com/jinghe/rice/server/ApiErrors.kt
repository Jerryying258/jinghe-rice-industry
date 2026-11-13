package com.jinghe.rice.server

import io.ktor.http.HttpStatusCode

class BusinessException(
    val code: String,
    override val message: String,
    val status: HttpStatusCode = HttpStatusCode.BadRequest,
) : RuntimeException(message)

fun invalidState(message: String = "当前订单状态不允许此操作") =
    BusinessException("INVALID_STATE", message, HttpStatusCode.Conflict)

fun notFound(message: String = "数据不存在") =
    BusinessException("NOT_FOUND", message, HttpStatusCode.NotFound)

fun unauthorized(message: String = "登录已失效，请重新登录") =
    BusinessException("UNAUTHORIZED", message, HttpStatusCode.Unauthorized)
