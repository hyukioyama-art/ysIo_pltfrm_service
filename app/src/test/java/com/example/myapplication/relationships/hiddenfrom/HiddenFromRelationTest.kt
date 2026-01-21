package com.example.myapplication.relationships.hiddenfrom

import com.example.myapplication.data.relationships.InMemoryRelationGraph
import com.example.myapplication.domain.relationships.RelationType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenFromRelationTest {

    @Test
    fun hiddenFrom_makesNodeNotVisibleToViewer() {
        val graph = InMemoryRelationGraph()
        val nodeId = "userA"
        val viewerId = "userB"

        // Default visibility
        assertTrue(graph.isVisibleTo(nodeId, viewerId))

        graph.addHiddenFrom(nodeId, viewerId)

        assertEquals(RelationType.HIDDEN_FROM, graph.getRelation(nodeId, viewerId))
        assertFalse(graph.isVisibleTo(nodeId, viewerId))
    }
}
