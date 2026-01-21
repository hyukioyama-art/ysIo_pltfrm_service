package com.example.myapplication.relationships.objecttypefunction

import com.example.myapplication.data.relationships.InMemoryObjectTypeFunctionRelation
import com.example.myapplication.domain.nodes.NodeStatus
import com.example.myapplication.domain.nodes.UserNode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ObjectTypeFunctionRelationTest {

    @Test
    fun allows_returnsTrueWhenRuleMatches() {
        val registry = InMemoryObjectTypeFunctionRelation()
        val requester = UserNode(id = "alice", publicKey = "k1", status = NodeStatus.ACTIVE, lastVerified = 0L)
        val target = UserNode(id = "docOwner", publicKey = "k2", status = NodeStatus.ACTIVE, lastVerified = 0L)

        registry.registerRule("document", "read") { _, _ -> true }

        assertTrue(registry.allows("document", "read", requester, target))
    }

    @Test
    fun allows_returnsFalseWhenRuleMissingOrDenied() {
        val registry = InMemoryObjectTypeFunctionRelation()
        val requester = UserNode(id = "bob", publicKey = "k1", status = NodeStatus.ACTIVE, lastVerified = 0L)
        val target = UserNode(id = "docOwner", publicKey = "k2", status = NodeStatus.ACTIVE, lastVerified = 0L)

        // No rule: should be false by default
        assertFalse(registry.allows("document", "delete", requester, target))

        registry.registerRule("document", "delete") { req, _ -> req.id.startsWith("admin") }

        assertFalse(registry.allows("document", "delete", requester, target))
    }
}
