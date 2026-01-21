package com.example.myapplication.domain.nodes

enum class NodeStatus { ACTIVE, PENDING, EXCLUDED, VERIFIED }

data class UserNode(
    val id: String,
    val publicKey: String,
    val status: NodeStatus,
    val lastVerified: Long
)
