package com.jinghe.rice.shared.model

data class ValidationResult(
    val valid: Boolean,
    val message: String = "",
)

object Validation {
    private val phonePattern = Regex("^1\\d{10}$")

    fun name(value: String): ValidationResult {
        val text = value.trim()
        return when {
            text.length !in 1..30 -> ValidationResult(false, "姓名应为 1 至 30 个字")
            else -> ValidationResult(true)
        }
    }

    fun phone(value: String): ValidationResult {
        val text = value.trim()
        return if (phonePattern.matches(text)) ValidationResult(true)
        else ValidationResult(false, "请输入 11 位手机号")
    }

    fun password(value: String): ValidationResult = when {
        value.length < 8 -> ValidationResult(false, "密码至少 8 位")
        value.all(Char::isDigit) -> ValidationResult(false, "密码不能全部为数字")
        else -> ValidationResult(true)
    }

    fun positiveMoney(value: Long): ValidationResult =
        if (value > 0) ValidationResult(true) else ValidationResult(false, "金额必须大于 0")

    fun formatMoney(cents: Long): String {
        val sign = if (cents < 0) "-" else ""
        val absolute = kotlin.math.abs(cents)
        return "¥$sign${absolute / 100}.${(absolute % 100).toString().padStart(2, '0')}"
    }

    fun formatWeight(kg: Double): String {
        val value = if (kg % 1.0 == 0.0) kg.toInt().toString() else kg.toString().trimEnd('0')
        return "$value kg"
    }
}
