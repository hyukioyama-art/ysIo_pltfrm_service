package com.example.myapplication.data

import android.util.Base64
import com.example.myapplication.domain.interfaces.AuthService
import com.example.myapplication.domain.models.AuthToken
import com.example.myapplication.domain.models.Credentials
import org.json.JSONObject
import java.util.UUID

class MockAuthService : AuthService {

    // Store local (demo). Em produção, isso viria do servidor/secure storage.
    private val validTokens = mutableSetOf<String>()

    override suspend fun authenticate(credentials: Credentials): AuthToken? {
        if (credentials.identifier.isNotEmpty() && credentials.secret.isNotEmpty()) {
            val issuedAt = System.currentTimeMillis()
            val exp = issuedAt + 3600000 // 1h

            // idService: autoridade/escopo anexados ao token
            val tokenValue = buildIdServiceToken(
                userId = credentials.identifier,
                scopes = listOf("health:read"),
                expiresAt = exp,
                issuer = "mock-auth"
            )

            validTokens.add(tokenValue)
            return AuthToken(tokenValue, exp)
        }
        return null
    }

    override suspend fun verify(token: AuthToken): Boolean {
        if (System.currentTimeMillis() > token.expiresAt) {
            validTokens.remove(token.value)
            return false
        }

        // Verificação básica de estrutura e exp (fail closed)
        val parsed = parseIdServiceToken(token.value) ?: return false
        val exp = parsed.optLong("exp", 0L)
        if (exp <= 0L || System.currentTimeMillis() > exp) {
            validTokens.remove(token.value)
            return false
        }

        // Restringe “autoridade”: exige scope mínimo para chamadas públicas
        val scopes = parsed.optJSONArray("scp")
        val hasHealthRead = (0 until (scopes?.length() ?: 0)).any { i -> scopes?.optString(i) == "health:read" }
        if (!hasHealthRead) return false

        return validTokens.contains(token.value)
    }

    override suspend fun revoke(token: AuthToken) {
        validTokens.remove(token.value)
    }

    private fun buildIdServiceToken(
        userId: String,
        scopes: List<String>,
        expiresAt: Long,
        issuer: String,
    ): String {
        // Header/payload estilo JWT (não assinado). Útil para demo e UI.
        val header = JSONObject()
            .put("typ", "JWT")
            .put("alg", "none")

        val payload = JSONObject()
            .put("jti", UUID.randomUUID().toString())
            .put("sub", userId)
            .put("iss", issuer)
            .put("scp", scopes)
            .put("exp", expiresAt)

        return encodeUrlSafe(header.toString()) + "." + encodeUrlSafe(payload.toString()) + "."
    }

    private fun parseIdServiceToken(token: String): JSONObject? {
        return try {
            val parts = token.split('.')
            if (parts.size < 2) return null
            val payloadJson = decodeUrlSafe(parts[1])
            JSONObject(payloadJson)
        } catch (_: Exception) {
            null
        }
    }

    private fun encodeUrlSafe(s: String): String {
        return Base64.encodeToString(s.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP)
    }

    private fun decodeUrlSafe(s: String): String {
        val bytes = Base64.decode(s, Base64.URL_SAFE or Base64.NO_WRAP)
        return String(bytes, Charsets.UTF_8)
    }
}
