package com.example.myapplication.domain.models

// Enums de controle
enum class AccessLevel { PUBLIC, FRIEND, PRIVATE, BLOCKED }
enum class NodeStatus { ACTIVE, PENDING, EXCLUDED, VERIFIED }
enum class RelationType { KNOWN_FRIEND, HIDDEN_FROM }

// Modelos de dados de Nó
data class UserNode(
    val id: String,
    val publicKey: String,
    val status: NodeStatus,
    val lastVerified: Long
)

// Modelo de Relação
data class Relation(
    val fromNode: String,
    val toNode: String,
    val type: RelationType
)

// Modelos de Autenticação
data class Credentials(val identifier: String, val secret: String)
data class AuthToken(val value: String, val expiresAt: Long)

