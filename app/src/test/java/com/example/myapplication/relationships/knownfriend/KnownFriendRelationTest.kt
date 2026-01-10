package com.example.myapplication.relationships.knownfriend

import com.example.myapplication.data.relationships.InMemoryRelationGraph
import com.example.myapplication.domain.models.RelationType
import org.junit.Assert.assertEquals
import org.junit.Test

class KnownFriendRelationTest {

    @Test
    fun knownFriend_isStoredAsRelation() {
        val graph = InMemoryRelationGraph()
        val from = "alice"
        val to = "bob"

        graph.addKnownFriend(from, to)

        assertEquals(RelationType.KNOWN_FRIEND, graph.getRelation(from, to))
    }
}
