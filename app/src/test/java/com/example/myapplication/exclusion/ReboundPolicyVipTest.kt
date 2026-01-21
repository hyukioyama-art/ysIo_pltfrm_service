package com.example.myapplication.exclusion

import com.example.myapplication.data.exclusion.BasicAutoExclusionEngine
import com.example.myapplication.domain.exclusion.ReboundPolicy
import com.example.myapplication.domain.nodes.NodeStatus
import com.example.myapplication.domain.nodes.UserNode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ReboundPolicyVipTest {

    @Test
    fun reboundPolicy_allowsOnlyVipNodesToReboundToVerified() = runBlocking {
        val engine = BasicAutoExclusionEngine()

        val vipPolicy = object : ReboundPolicy {
            override fun canRebound(node: UserNode): Boolean = node.id.startsWith("vip")
            override fun onSuccessRebound(node: UserNode): NodeStatus = NodeStatus.VERIFIED
        }

        engine.setReboundPolicy(vipPolicy)

        val regularNode = UserNode("regular_1", "key", NodeStatus.EXCLUDED, System.currentTimeMillis())
        engine.monitorNode(regularNode)
        assertEquals(NodeStatus.EXCLUDED, engine.verifyNode(regularNode))

        val vipNode = UserNode("vip_1", "key", NodeStatus.EXCLUDED, System.currentTimeMillis())
        engine.monitorNode(vipNode)
        assertEquals(NodeStatus.VERIFIED, engine.verifyNode(vipNode))
    }
}
