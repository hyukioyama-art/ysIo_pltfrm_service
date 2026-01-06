package com.example.myapplication

import com.example.myapplication.data.BasicAutoExclusionEngine
import com.example.myapplication.data.InMemoryRelationGraph
import com.example.myapplication.data.StandardAccessControlService
import com.example.myapplication.domain.interfaces.ReboundPolicy
import com.example.myapplication.domain.models.AccessLevel
import com.example.myapplication.domain.models.NodeStatus
import com.example.myapplication.domain.models.RelationType
import com.example.myapplication.domain.models.UserNode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ArchitectureTest {

    @Test
    fun testRelationGraph_HiddenFrom() {
        val graph = InMemoryRelationGraph()
        val userA = "userA"
        val userB = "userB"

        // Default visibility (assuming public/open by default in implementation for unknown)
        assertTrue("Node should be visible by default", graph.isVisibleTo(userA, userB))

        // Add HiddenFrom
        graph.addHiddenFrom(userA, userB)

        // Verify relation
        assertEquals(RelationType.HIDDEN_FROM, graph.getRelation(userA, userB))
        assertFalse("Node should not be visible when HIDDEN_FROM is set", graph.isVisibleTo(userA, userB))
    }

    @Test
    fun testAccessControl_BlockedWhenExcluded() {
        val graph = InMemoryRelationGraph()
        val accessControl = StandardAccessControlService(graph)

        val activeNode = UserNode("1", "key1", NodeStatus.ACTIVE, 0L)
        val excludedNode = UserNode("2", "key2", NodeStatus.EXCLUDED, 0L)

        // Active accessing Excluded -> False
        assertFalse("Should not access excluded node", accessControl.canAccess(activeNode, excludedNode))

        // Excluded accessing Active -> False
        assertFalse("Excluded node should not have access", accessControl.canAccess(excludedNode, activeNode))
    }

    @Test
    fun testAccessControl_AccessLevels() {
        val graph = InMemoryRelationGraph()
        val service = StandardAccessControlService(graph)

        val alice = UserNode("alice", "keyA", NodeStatus.ACTIVE, 0L)
        val bob = UserNode("bob", "keyB", NodeStatus.ACTIVE, 0L)

        // Initially Public
        assertEquals(AccessLevel.PUBLIC, service.getAccessLevel(bob, alice))

        // Make Friends
        graph.addKnownFriend(alice.id, bob.id)
        assertEquals("Should be FRIEND level", AccessLevel.FRIEND, service.getAccessLevel(bob, alice))

        // Block/Hide
        graph.addHiddenFrom(alice.id, bob.id)
        assertFalse("Should not verify access if hidden", service.canAccess(bob, alice))
    }

    @Test
    fun testAutoExclusion_TimeoutLogic() {
        runBlocking {
            val engine = BasicAutoExclusionEngine()

            // 1. Node verified recently -> ACTIVE
            val recentNode = UserNode("n1", "k1", NodeStatus.ACTIVE, System.currentTimeMillis())
            engine.monitorNode(recentNode)

            val statusRecent = engine.verifyNode(recentNode)
            assertEquals("Recent node should remain ACTIVE", NodeStatus.ACTIVE, statusRecent)

            // 2. Node verified long ago (simulated > 24h) -> PENDING
            val oldTime = System.currentTimeMillis() - (25 * 60 * 60 * 1000L) // 25 hours ago
            val oldNode = UserNode("n2", "k2", NodeStatus.ACTIVE, oldTime)

            engine.monitorNode(oldNode)

            val statusOld = engine.verifyNode(oldNode)

            // In BasicAutoExclusionEngine, timeout triggers PENDING status
            assertEquals("Stale node should become PENDING", NodeStatus.PENDING, statusOld)
        }
    }

    @Test
    fun testReboundPolicy() {
        runBlocking {
            val engine = BasicAutoExclusionEngine()

            // Define a strict rebound policy: Only allow rebound if ID starts with "vip"
            val vipPolicy = object : ReboundPolicy {
                override fun canRebound(node: UserNode): Boolean {
                    return node.id.startsWith("vip")
                }

                override fun onSuccessRebound(node: UserNode): NodeStatus {
                    return NodeStatus.VERIFIED // Upgrade to VERIFIED instead of just ACTIVE
                }
            }

            engine.setReboundPolicy(vipPolicy)

            // 1. Regular node excluded
            val regularNode = UserNode("regular_1", "key", NodeStatus.EXCLUDED, System.currentTimeMillis())
            engine.monitorNode(regularNode)

            // Verify: Should remain EXCLUDED because policy returns false
            val statusRegular = engine.verifyNode(regularNode)
            assertEquals("Regular node should stay excluded", NodeStatus.EXCLUDED, statusRegular)

            // 2. VIP node excluded but with fresh verification
            val vipNode = UserNode("vip_1", "key", NodeStatus.EXCLUDED, System.currentTimeMillis())
            engine.monitorNode(vipNode)

            // Verify: Should rebound to VERIFIED
            val statusVip = engine.verifyNode(vipNode)
            assertEquals("VIP node should rebound", NodeStatus.VERIFIED, statusVip)
        }
    }
}
