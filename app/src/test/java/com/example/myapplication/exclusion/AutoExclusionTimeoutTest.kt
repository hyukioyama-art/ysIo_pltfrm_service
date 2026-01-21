package com.example.myapplication.exclusion

import com.example.myapplication.data.exclusion.BasicAutoExclusionEngine
import com.example.myapplication.domain.nodes.NodeStatus
import com.example.myapplication.domain.nodes.UserNode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoExclusionTimeoutTest {

    @Test
    fun verifyNode_marksStaleActiveNodeAsPending() = runBlocking {
        val engine = BasicAutoExclusionEngine()

        val recentNode = UserNode("n1", "k1", NodeStatus.ACTIVE, System.currentTimeMillis())
        engine.monitorNode(recentNode)
        assertEquals(NodeStatus.ACTIVE, engine.verifyNode(recentNode))

        val oldTime = System.currentTimeMillis() - (25 * 60 * 60 * 1000L)
        val oldNode = UserNode("n2", "k2", NodeStatus.ACTIVE, oldTime)
        engine.monitorNode(oldNode)

        assertEquals(NodeStatus.PENDING, engine.verifyNode(oldNode))
    }
}
