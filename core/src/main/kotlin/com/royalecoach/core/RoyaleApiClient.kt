package com.royalecoach.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

class RoyaleApiException(message: String, val status: Int = 0) : Exception(message)

/**
 * Cliente de la API oficial. Por defecto usa el proxy de RoyaleAPI, que tiene una IP fija
 * (45.79.218.79): así la API key funciona aunque la tablet cambie de red.
 *
 * Las llamadas son bloqueantes: desde Android hay que llamarlas fuera del hilo principal.
 */
class RoyaleApiClient(
    private val token: String,
    private val baseUrl: String = PROXY_BASE_URL,
) {
    companion object {
        const val PROXY_BASE_URL = "https://proxy.royaleapi.dev/v1"
        const val OFFICIAL_BASE_URL = "https://api.clashroyale.com/v1"
        const val PROXY_IP = "45.79.218.79"

        private val VALID_TAG_CHARS = "0289PYLQGRJCUV".toSet()

        val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

        /**
         * Normaliza un tag: mayúsculas, sin '#', y la letra O se cambia por cero
         * (los tags de Supercell no usan la letra O). Devuelve null si no es válido.
         */
        fun normalizeTag(tag: String): String? {
            val cleaned = tag.trim().uppercase().replace("#", "").replace("O", "0")
            if (cleaned.isEmpty() || cleaned.any { it !in VALID_TAG_CHARS }) return null
            return cleaned
        }
    }

    fun player(tag: String): Player = get("players/%23${encodedTag(tag)}")

    fun battleLog(tag: String): List<Battle> = get("players/%23${encodedTag(tag)}/battlelog")

    fun cards(): List<Card> = get<CardList>("cards").items

    private fun encodedTag(tag: String): String =
        normalizeTag(tag) ?: throw RoyaleApiException("El tag de jugador no es válido.")

    @Serializable
    private data class ErrorBody(val reason: String? = null, val message: String? = null)

    private inline fun <reified T> get(path: String): T {
        if (token.isBlank()) throw RoyaleApiException("Falta la API key. Agrégala en Ajustes.")
        val conn = (URL("$baseUrl/$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = conn.responseCode
            if (status !in 200..299) {
                val body = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val err = runCatching { json.decodeFromString<ErrorBody>(body) }.getOrNull()
                throw RoyaleApiException(errorMessage(status, err?.reason, err?.message), status)
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            return try {
                json.decodeFromString<T>(text)
            } catch (e: Exception) {
                throw RoyaleApiException("Respuesta inesperada de la API: ${e.message}")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun errorMessage(status: Int, reason: String?, message: String?): String = when (status) {
        403 -> "Acceso denegado (403). Revisa que tu API key esté creada con la IP $PROXY_IP (proxy de RoyaleAPI). ${message.orEmpty()}"
        404 -> "No se encontró el jugador. Revisa el tag."
        429 -> "Demasiadas peticiones. Espera un momento."
        503 -> "La API de Clash Royale está en mantenimiento."
        else -> "Error $status: ${reason.orEmpty()} ${message.orEmpty()}"
    }
}
