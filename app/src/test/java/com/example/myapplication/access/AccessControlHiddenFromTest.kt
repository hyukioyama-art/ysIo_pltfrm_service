package com.example.myapplication.access

import com.example.myapplication.data.access.StandardAccessControlService
import com.example.myapplication.data.relationships.InMemoryRelationGraph
import com.example.myapplication.domain.nodes.NodeStatus
import com.example.myapplication.domain.nodes.UserNode
import org.junit.Assert.assertFalse
import org.junit.Test

class AccessControlHiddenFromTest {

    @Test
    fun canAccess_isFalse_whenTargetHidesRequester() {
        val graph = InMemoryRelationGraph()
        val service = StandardAccessControlService(graph)

        val alice = UserNode("alice", "keyA", NodeStatus.ACTIVE, 0L)
        val bob = UserNode("bob", "keyB", NodeStatus.ACTIVE, 0L)

        // Target (alice) hides requester (bob)
        graph.addHiddenFrom(alice.id, bob.id)

        assertFalse(service.canAccess(bob, alice))
    }
}
