package com.example.myapplication.data

import java.net.HttpURLConnection
import java.net.URL

data class HealthResult(
    val ok: Boolean,
    val httpCode: Int,
    val latencyMs: Long,
    val resolvedUrl: String,
    val error: String? = null,
)

class ServiceHealthClient {
    companion object {
        const val HEADER_RELEVANT_HISTORY_PROP = "X-Relevant-History-Prop"
    }

    /**
     * GET {baseUrl}{path}
     * Regras:
     * - Exige RelevantHistoryProp (fail-closed). Se ausente, retorna httpCode=400.
     * - Bearer token é opcional (servidor decide).
     */
    fun check(
        baseUrl: String,
        path: String = "/health",
        bearerToken: String? = null,
        relevantHistoryProp: String,
    ): HealthResult {
        val normalized = baseUrl.trim().removeSuffix("/")
        val resolved = normalized + (if (path.startsWith("/")) path else "/$path")

        if (relevantHistoryProp.isBlank()) {
            return HealthResult(
                ok = false,
                httpCode = 400,
                latencyMs = 0,
                resolvedUrl = resolved,
                error = "missing RelevantHistoryProp",
            )
        }

        val start = System.nanoTime()
        return try {
            val conn = (URL(resolved).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/json")
                setRequestProperty(HEADER_RELEVANT_HISTORY_PROP, relevantHistoryProp)
                if (!bearerToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $bearerToken")
                }
            }

            val code = conn.responseCode
            // Consome stream para fechar conexão de forma limpa
            try {
                (if (code in 200..299) conn.inputStream else conn.errorStream)?.use { it.readBytes() }
            } catch (_: Exception) {
                // ignore
            } finally {
                conn.disconnect()
            }

            val latency = (System.nanoTime() - start) / 1_000_000
            HealthResult(ok = code in 200..299, httpCode = code, latencyMs = latency, resolvedUrl = resolved)
        } catch (e: Exception) {
            val latency = (System.nanoTime() - start) / 1_000_000
            HealthResult(ok = false, httpCode = -1, latencyMs = latency, resolvedUrl = resolved, error = e.message)
        }
    }
}
