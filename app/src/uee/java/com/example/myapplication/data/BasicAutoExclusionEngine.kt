package com.example.myapplication.data

import com.example.myapplication.domain.interfaces.AutoExclusionEngine
import com.example.myapplication.domain.interfaces.ReboundPolicy
import com.example.myapplication.domain.models.NodeStatus
import com.example.myapplication.domain.models.UserNode
import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentHashMap

class BasicAutoExclusionEngine : AutoExclusionEngine {

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val listeners = mutableListOf<(UserNode, NodeStatus) -> Unit>()
    private var reboundPolicy: ReboundPolicy? = null

    // Simulação de registro de nós para verificação
    private val monitoredNodes = ConcurrentHashMap<String, UserNode>()

    // Limiar de tempo para considerar um nó "estagnado" ou inválido (ex: 24h)
    private val VERIFICATION_TIMEOUT = 24 * 60 * 60 * 1000L

    override suspend fun startRealTimeVerification() {
        scope.launch {
            while (isActive) {
                // Loop de verificação periódica
                monitoredNodes.values.forEach { node ->
                    verifyNode(node)
                }
                delay(10000) // Verifica a cada 10 segundos na demo
            }
        }
    }

    override suspend fun verifyNode(node: UserNode): NodeStatus {
        val currentTime = System.currentTimeMillis()
        var newStatus = node.status

        // Lógica de Exclusão Automática
        // Exemplo: Se o nó não foi verificado há muito tempo, marca como PENDING ou EXCLUDED
        if (currentTime - node.lastVerified > VERIFICATION_TIMEOUT) {
            if (node.status == NodeStatus.ACTIVE) {
                newStatus = NodeStatus.PENDING
                excludeNode(node.id, "Verification timeout")
            }
        } else {
            // Lógica de Rebound (Recuperação)
            if (node.status != NodeStatus.ACTIVE && node.status != NodeStatus.VERIFIED) {
                val policy = reboundPolicy

                // Se existe política e ela permite rebote OR comportamento padrão para PENDING
                if (policy != null && policy.canRebound(node)) {
                    newStatus = policy.onSuccessRebound(node)
                    if (newStatus != node.status) {
                        updateNodeStatus(node, newStatus)
                    }
                } else if (policy == null && node.status == NodeStatus.PENDING) {
                    // Default fallback: PENDING -> ACTIVE if verified
                    newStatus = NodeStatus.ACTIVE
                    updateNodeStatus(node, newStatus)
                }
            }
        }

        return newStatus
    }

    override suspend fun excludeNode(nodeId: String, reason: String) {
        val node = monitoredNodes[nodeId]
        if (node != null && node.status != NodeStatus.EXCLUDED) {
            updateNodeStatus(node, NodeStatus.EXCLUDED)
            println("Node $nodeId excluded. Reason: $reason")
        }
    }

    override fun onNodeStatusChange(callback: (UserNode, NodeStatus) -> Unit) {
        listeners.add(callback)
    }

    override fun setReboundPolicy(policy: ReboundPolicy) {
        this.reboundPolicy = policy
    }

    private fun updateNodeStatus(node: UserNode, newStatus: NodeStatus) {
        val updatedNode = node.copy(status = newStatus)
        monitoredNodes[node.id] = updatedNode
        notifyStatusChange(updatedNode, newStatus)
    }

    private fun notifyStatusChange(node: UserNode, status: NodeStatus) {
        listeners.forEach { it(node, status) }
    }

    // Método auxiliar para adicionar nós ao monitoramento (não estava na interface original mas é necessário para funcionar)
    fun monitorNode(node: UserNode) {
        monitoredNodes[node.id] = node
    }
}
