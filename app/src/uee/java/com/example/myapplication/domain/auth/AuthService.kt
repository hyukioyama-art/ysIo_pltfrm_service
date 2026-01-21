package com.example.myapplication.domain.auth

interface AuthService {
    suspend fun authenticate(credentials: Credentials): AuthToken?
    suspend fun verify(token: AuthToken): Boolean
    suspend fun revoke(token: AuthToken)
}
