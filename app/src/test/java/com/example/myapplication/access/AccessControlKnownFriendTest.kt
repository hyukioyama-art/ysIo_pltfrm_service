package com.example.myapplication.access

import com.example.myapplication.data.access.StandardAccessControlService
import com.example.myapplication.data.relationships.InMemoryRelationGraph
import com.example.myapplication.domain.access.AccessLevel
import com.example.myapplication.domain.nodes.NodeStatus
import com.example.myapplication.domain.nodes.UserNode
import org.junit.Assert.assertEquals
import org.junit.Test

class AccessControlKnownFriendTest {

    @Test
    fun getAccessLevel_isFriend_whenTargetMarksRequesterAsKnownFriend() {
        val graph = InMemoryRelationGraph()
        val service = StandardAccessControlService(graph)

        val alice = UserNode("alice", "keyA", NodeStatus.ACTIVE, 0L)
        val bob = UserNode("bob", "keyB", NodeStatus.ACTIVE, 0L)

        assertEquals(AccessLevel.PUBLIC, service.getAccessLevel(bob, alice))

        // Relation is stored on the target -> requester edge
        graph.addKnownFriend(alice.id, bob.id)

        assertEquals(AccessLevel.FRIEND, service.getAccessLevel(bob, alice))
    }
}
