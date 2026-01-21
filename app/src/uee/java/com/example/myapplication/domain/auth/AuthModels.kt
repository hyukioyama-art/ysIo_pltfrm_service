package com.example.myapplication.domain.auth

data class Credentials(val identifier: String, val secret: String)

data class AuthToken(val value: String, val expiresAt: Long)
