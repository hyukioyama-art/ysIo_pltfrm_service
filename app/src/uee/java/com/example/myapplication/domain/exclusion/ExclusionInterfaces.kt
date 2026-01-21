package com.example.myapplication.domain.exclusion

import com.example.myapplication.domain.nodes.NodeStatus
import com.example.myapplication.domain.nodes.UserNode

interface AutoExclusionEngine {
    suspend fun startRealTimeVerification()
    suspend fun verifyNode(node: UserNode): NodeStatus
    suspend fun excludeNode(nodeId: String, reason: String)
    fun onNodeStatusChange(callback: (UserNode, NodeStatus) -> Unit)
    fun setReboundPolicy(policy: ReboundPolicy)
}

/**
 * Strategy for nodes to recover (rebound) from non-active states.
 */
interface ReboundPolicy {
    fun canRebound(node: UserNode): Boolean
    fun onSuccessRebound(node: UserNode): NodeStatus
}
