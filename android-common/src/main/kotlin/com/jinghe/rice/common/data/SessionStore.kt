package com.jinghe.rice.common.data

import android.content.Context
import androidx.core.content.edit
import com.jinghe.rice.shared.model.AuthResponse
import com.jinghe.rice.shared.model.UserRole
import kotlinx.serialization.json.Json

class SessionStore(context: Context, fileName: String = "jinghe_session") {
    private val preferences = context.getSharedPreferences(fileName, Context.MODE_PRIVATE)

    var token: String?
        get() = preferences.getString("token", null)
        set(value) = preferences.edit { if (value == null) remove("token") else putString("token", value) }

    var role: UserRole?
        get() = preferences.getString("role", null)?.let(UserRole::valueOf)
        set(value) = preferences.edit { if (value == null) remove("role") else putString("role", value.name) }

    var displayName: String
        get() = preferences.getString("display_name", "").orEmpty()
        set(value) = preferences.edit { putString("display_name", value) }

    var apiBaseUrl: String
        get() = preferences.getString("api_base_url", "http://10.0.2.2:8080").orEmpty()
        set(value) = preferences.edit { putString("api_base_url", value) }

    var privacyAccepted: Boolean
        get() = preferences.getBoolean("privacy_accepted", false)
        set(value) = preferences.edit { putBoolean("privacy_accepted", value) }

    fun save(auth: AuthResponse) {
        token = auth.token
        role = auth.role
        displayName = auth.customer?.name ?: auth.merchant?.username.orEmpty()
    }

    fun clear() {
        token = null
        role = null
        displayName = ""
        preferences.edit { remove("cart") }
    }

    fun saveCart(raw: String) {
        preferences.edit { putString("cart", raw) }
    }

    fun loadCart(): String? = preferences.getString("cart", null)

    fun newClientOrderId(): String =
        "cust-${System.currentTimeMillis()}-${(100000..999999).random()}"
}
