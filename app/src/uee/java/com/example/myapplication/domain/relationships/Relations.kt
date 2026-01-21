package com.example.myapplication.domain.relationships

import com.example.myapplication.domain.nodes.UserNode

enum class RelationType { KNOWN_FRIEND, HIDDEN_FROM }

data class Relation(
    val fromNode: String,
    val toNode: String,
    val type: RelationType
)

interface RelationGraph {
    fun addKnownFriend(from: String, to: String)
    fun addHiddenFrom(from: String, to: String)
    fun getRelation(from: String, to: String): RelationType?
    fun isVisibleTo(nodeId: String, viewerId: String): Boolean
}

/**
 * Abstraction to decide access based on (objectType, function) semantics.
 */
interface ObjectTypeFunctionRelation {
    fun registerRule(
        objectType: String,
        function: String,
        rule: (requester: UserNode, target: UserNode) -> Boolean,
    )

    fun allows(objectType: String, function: String, requester: UserNode, target: UserNode): Boolean
}
