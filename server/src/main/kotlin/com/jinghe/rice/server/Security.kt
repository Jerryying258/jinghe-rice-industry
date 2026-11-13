package com.jinghe.rice.server

import com.jinghe.rice.shared.model.UserRole
import org.mindrot.jbcrypt.BCrypt
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Base64

data class SessionUser(
    val role: UserRole,
    val subjectId: String,
    val username: String,
)

object PasswordSecurity {
    fun hash(raw: String): String = BCrypt.hashpw(raw, BCrypt.gensalt(12))

    fun verify(raw: String, hash: String): Boolean = runCatching {
        BCrypt.checkpw(raw, hash)
    }.getOrDefault(false)
}

object SessionTokens {
    private val random = SecureRandom()

    fun newToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun digest(token: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(token.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun expiresAt(role: UserRole): String {
        val days = if (role == UserRole.CUSTOMER) 365L else 30L
        return Instant.now().plus(days, ChronoUnit.DAYS).toString()
    }
}
