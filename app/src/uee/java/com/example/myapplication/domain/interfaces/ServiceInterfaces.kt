package com.example.myapplication.domain.interfaces

import com.example.myapplication.domain.models.*

interface AuthService {
    suspend fun authenticate(credentials: Credentials): AuthToken?
    suspend fun verify(token: AuthToken): Boolean
    suspend fun revoke(token: AuthToken)
}

interface AccessControlService {
    fun canAccess(requester: UserNode, target: UserNode): Boolean
    fun getAccessLevel(requester: UserNode, target: UserNode): AccessLevel
}

interface RelationGraph {
    fun addKnownFriend(from: String, to: String)
    fun addHiddenFrom(from: String, to: String)
    fun getRelation(from: String, to: String): RelationType?
    fun isVisibleTo(nodeId: String, viewerId: String): Boolean
}

interface AutoExclusionEngine {
    suspend fun startRealTimeVerification()
    suspend fun verifyNode(node: UserNode): NodeStatus
    suspend fun excludeNode(nodeId: String, reason: String)
    fun onNodeStatusChange(callback: (UserNode, NodeStatus) -> Unit)
    fun setReboundPolicy(policy: ReboundPolicy)
}

/**
 * Interface defining strategies for nodes to recover (rebound) from
 * negative states (PENDING, EXCLUDED) back to ACTIVE/VERIFIED.
 */
interface ReboundPolicy {
    fun canRebound(node: UserNode): Boolean
    fun onSuccessRebound(node: UserNode): NodeStatus
}
