package com.example.myapplication.access

import com.example.myapplication.data.access.StandardAccessControlService
import com.example.myapplication.data.relationships.InMemoryRelationGraph
import com.example.myapplication.domain.nodes.NodeStatus
import com.example.myapplication.domain.nodes.UserNode
import org.junit.Assert.assertFalse
import org.junit.Test

class AccessControlExcludedNodesTest {

    @Test
    fun canAccess_isFalse_whenRequesterOrTargetIsExcluded() {
        val graph = InMemoryRelationGraph()
        val accessControl = StandardAccessControlService(graph)

        val activeNode = UserNode("1", "key1", NodeStatus.ACTIVE, 0L)
        val excludedNode = UserNode("2", "key2", NodeStatus.EXCLUDED, 0L)

        assertFalse(accessControl.canAccess(activeNode, excludedNode))
        assertFalse(accessControl.canAccess(excludedNode, activeNode))
    }
}
