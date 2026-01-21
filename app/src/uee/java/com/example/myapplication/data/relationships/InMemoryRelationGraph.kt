package com.example.myapplication.data.relationships

import com.example.myapplication.domain.relationships.RelationGraph
import com.example.myapplication.domain.relationships.RelationType
import java.util.concurrent.ConcurrentHashMap

// Implementação em memória do grafo de relações
// Coesão: Focada apenas no armazenamento e recuperação de arestas do grafo.
class InMemoryRelationGraph : RelationGraph {

    // Armazena relações como "FromNode" -> Map<ToNode, RelationType>
    private val relations = ConcurrentHashMap<String, ConcurrentHashMap<String, RelationType>>()

    override fun addKnownFriend(from: String, to: String) {
        addRelation(from, to, RelationType.KNOWN_FRIEND)
    }

    override fun addHiddenFrom(from: String, to: String) {
        addRelation(from, to, RelationType.HIDDEN_FROM)
    }

    private fun addRelation(from: String, to: String, type: RelationType) {
        relations.computeIfAbsent(from) { ConcurrentHashMap() }[to] = type
    }

    override fun getRelation(from: String, to: String): RelationType? {
        return relations[from]?.get(to)
    }

    override fun isVisibleTo(nodeId: String, viewerId: String): Boolean {
        val relation = getRelation(nodeId, viewerId)
        // Se explicitamente escondido (hiddenFrom), retorna falso.
        if (relation == RelationType.HIDDEN_FROM) return false

        // Política padrão: Se não há bloqueio explícito, e não é privado por padrão (simplificação), é visível.
        // No contexto de "hiddenFrom", assume-se visibilidade a menos que oculto ou se o sistema for "allow-list only".
        // Aqui assumimos que hiddenFrom é uma exceção negativa forte.
        return true
    }
}
