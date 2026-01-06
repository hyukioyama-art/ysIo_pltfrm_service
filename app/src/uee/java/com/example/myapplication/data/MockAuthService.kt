package com.example.myapplication.data

import com.example.myapplication.domain.interfaces.AuthService
import com.example.myapplication.domain.models.AuthToken
import com.example.myapplication.domain.models.Credentials
import java.util.UUID

class MockAuthService : AuthService {

    // Simulação simples com token fixo ou gerado
    private val validTokens = mutableSetOf<String>()

    override suspend fun authenticate(credentials: Credentials): AuthToken? {
        // Lógica mock: aceita qualquer usuário "admin" com senha "secret"
        // ou qualquer credencial não vazia para teste
        if (credentials.identifier.isNotEmpty() && credentials.secret.isNotEmpty()) {
            val tokenValue = UUID.randomUUID().toString()
            validTokens.add(tokenValue)
            // Token válido por 1 hora
            return AuthToken(tokenValue, System.currentTimeMillis() + 3600000)
        }
        return null
    }

    override suspend fun verify(token: AuthToken): Boolean {
        if (System.currentTimeMillis() > token.expiresAt) {
            validTokens.remove(token.value)
            return false
        }
        return validTokens.contains(token.value)
    }

    override suspend fun revoke(token: AuthToken) {
        validTokens.remove(token.value)
    }
}

