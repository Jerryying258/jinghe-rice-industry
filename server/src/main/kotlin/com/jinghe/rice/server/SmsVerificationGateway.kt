package com.jinghe.rice.server

/**
 * First-version seam for SMS verification. The concrete provider can be supplied later without
 * changing customer or session contracts.
 */
fun interface SmsVerificationGateway {
    suspend fun sendCode(phone: String, code: String)
}

object DisabledSmsVerificationGateway : SmsVerificationGateway {
    override suspend fun sendCode(phone: String, code: String) {
        throw BusinessException(
            "SMS_NOT_ENABLED",
            "第一版未启用短信验证码",
            io.ktor.http.HttpStatusCode.NotImplemented,
        )
    }
}
