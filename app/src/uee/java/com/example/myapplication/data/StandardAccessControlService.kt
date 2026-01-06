package com.example.myapplication.data

import com.example.myapplication.domain.interfaces.AccessControlService
import com.example.myapplication.domain.interfaces.RelationGraph
import com.example.myapplication.domain.models.AccessLevel
import com.example.myapplication.domain.models.NodeStatus
import com.example.myapplication.domain.models.RelationType
import com.example.myapplication.domain.models.UserNode

// Implementação de Controle de Acesso
class StandardAccessControlService(private val relationGraph: RelationGraph) : AccessControlService {

    override fun canAccess(requester: UserNode, target: UserNode): Boolean {
        // Regra 1: Nós excluídos ou bloqueados nunca têm acesso
        if (requester.status == NodeStatus.EXCLUDED || target.status == NodeStatus.EXCLUDED) {
            return false
        }

        // Regra 2: Se o alvo marcou o solicitante como "HIDDEN_FROM", acesso negado.
        if (relationGraph.getRelation(target.id, requester.id) == RelationType.HIDDEN_FROM) {
            return false
        }

        return true
    }

    override fun getAccessLevel(requester: UserNode, target: UserNode): AccessLevel {
        if (!canAccess(requester, target)) return AccessLevel.BLOCKED

        val relation = relationGraph.getRelation(target.id, requester.id)
        return when (relation) {
            RelationType.KNOWN_FRIEND -> AccessLevel.FRIEND
            null -> AccessLevel.PUBLIC // Default public behavior
            else -> AccessLevel.PRIVATE
        }
    }
}

