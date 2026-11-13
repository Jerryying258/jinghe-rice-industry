package com.jinghe.rice.common.network

import com.jinghe.rice.shared.model.ApiError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

class ApiException(
    val code: String,
    override val message: String,
    val statusCode: Int = 0,
) : Exception(message)

class ApiClient(
    baseUrl: String,
    private val tokenProvider: () -> String?,
) {
    @Volatile
    var baseUrl: String = normalizeBaseUrl(baseUrl)

    suspend fun <T> get(path: String, serializer: KSerializer<T>): T =
        execute("GET", path, null, null, serializer)

    suspend fun <T, B> post(
        path: String,
        body: B,
        bodySerializer: KSerializer<B>,
        responseSerializer: KSerializer<T>,
    ): T = execute("POST", path, body, bodySerializer, responseSerializer)

    suspend fun <T> postEmpty(path: String, serializer: KSerializer<T>): T =
        execute("POST", path, Unit, Unit.serializer(), serializer)

    suspend fun <T, B> put(
        path: String,
        body: B,
        bodySerializer: KSerializer<B>,
        responseSerializer: KSerializer<T>,
    ): T = execute("PUT", path, body, bodySerializer, responseSerializer)

    suspend fun <T, B> patch(
        path: String,
        body: B,
        bodySerializer: KSerializer<B>,
        responseSerializer: KSerializer<T>,
    ): T = execute("PATCH", path, body, bodySerializer, responseSerializer)

    suspend fun <T> delete(path: String, serializer: KSerializer<T>): T =
        execute("DELETE", path, null, null, serializer)

    suspend fun uploadImage(
        path: String,
        fileName: String,
        contentType: String,
        bytes: ByteArray,
    ): String = withContext(Dispatchers.IO) {
        val boundary = "JingheBoundary${System.currentTimeMillis()}"
        val connection = open(path)
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        connection.outputStream.use { output ->
            output.write(
                (
                    "--$boundary\r\n" +
                        "Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n" +
                        "Content-Type: $contentType\r\n\r\n"
                    ).toByteArray(),
            )
            output.write(bytes)
            output.write("\r\n--$boundary--\r\n".toByteArray())
        }
        readResponse(connection, wireJson)
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T, B> execute(
        method: String,
        path: String,
        body: B?,
        bodySerializer: KSerializer<B>?,
        responseSerializer: KSerializer<T>,
    ): T = withContext(Dispatchers.IO) {
        val connection = open(path)
        connection.requestMethod = method
        if (bodySerializer != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use {
                it.write(wireJson.encodeToString(bodySerializer, body as B).toByteArray(Charsets.UTF_8))
            }
        }
        val payload = readResponse(connection, wireJson)
        wireJson.decodeFromString(responseSerializer, payload)
    }

    private fun open(path: String): HttpURLConnection {
        val url = URL("${baseUrl.trimEnd('/')}/${path.trimStart('/')}")
        return (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            tokenProvider()?.let { setRequestProperty("Authorization", "Bearer $it") }
        }
    }

    private fun readResponse(connection: HttpURLConnection, json: Json): String {
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val payload = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (status !in 200..299) {
            val error = runCatching { json.decodeFromString<ApiError>(payload) }.getOrNull()
            throw ApiException(
                error?.code ?: "HTTP_$status",
                error?.message ?: if (payload.isBlank()) "服务请求失败" else payload.take(220),
                status,
            )
        }
        return payload
    }

    companion object {
        private val wireJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun normalizeBaseUrl(value: String): String {
            val trimmed = value.trim().trimEnd('/')
            return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed
            else "http://$trimmed"
        }
    }
}
