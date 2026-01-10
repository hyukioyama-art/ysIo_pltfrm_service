package com.example.myapplication.access

import com.example.myapplication.data.StandardAccessControlService
import com.example.myapplication.data.relationships.InMemoryRelationGraph
import com.example.myapplication.domain.models.AccessLevel
import com.example.myapplication.domain.models.NodeStatus
import com.example.myapplication.domain.models.UserNode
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
