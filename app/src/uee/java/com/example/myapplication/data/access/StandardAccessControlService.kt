package com.example.myapplication.data.access

import com.example.myapplication.domain.access.AccessControlService
import com.example.myapplication.domain.access.AccessLevel
import com.example.myapplication.domain.nodes.NodeStatus
import com.example.myapplication.domain.nodes.UserNode
import com.example.myapplication.domain.relationships.RelationGraph
import com.example.myapplication.domain.relationships.RelationType

// Implements access-control decisions using the relation graph and node status.
class StandardAccessControlService(private val relationGraph: RelationGraph) : AccessControlService {

    override fun canAccess(requester: UserNode, target: UserNode): Boolean {
        // Rule 1: excluded nodes can neither request nor be targeted.
        if (requester.status == NodeStatus.EXCLUDED || target.status == NodeStatus.EXCLUDED) {
            return false
        }

        // Rule 2: target hides requester.
        if (relationGraph.getRelation(target.id, requester.id) == RelationType.HIDDEN_FROM) {
            return false
        }

        return true
    }

    override fun getAccessLevel(requester: UserNode, target: UserNode): AccessLevel {
        if (!canAccess(requester, target)) return AccessLevel.BLOCKED

        val relation = relationGraph.getRelation(target.id, requester.id)
        return when (relation) {
            RelationType.KNOWN_FRIEND -> AccessLevel.FRIEND
            null -> AccessLevel.PUBLIC // Default public behavior
            else -> AccessLevel.PRIVATE
        }
    }
}