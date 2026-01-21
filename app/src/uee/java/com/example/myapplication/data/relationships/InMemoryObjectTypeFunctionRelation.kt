package com.example.myapplication.data.relationships

import com.example.myapplication.domain.nodes.UserNode
import com.example.myapplication.domain.relationships.ObjectTypeFunctionRelation
import java.util.concurrent.ConcurrentHashMap

class InMemoryObjectTypeFunctionRelation : ObjectTypeFunctionRelation {

    private val rules = ConcurrentHashMap<Pair<String, String>, (UserNode, UserNode) -> Boolean>()

    override fun registerRule(
        objectType: String,
        function: String,
        rule: (requester: UserNode, target: UserNode) -> Boolean,
    ) {
        rules[objectType to function] = rule
    }

    override fun allows(
        objectType: String,
        function: String,
        requester: UserNode,
        target: UserNode,
    ): Boolean {
        return rules[objectType to function]?.invoke(requester, target) ?: false
    }
}
