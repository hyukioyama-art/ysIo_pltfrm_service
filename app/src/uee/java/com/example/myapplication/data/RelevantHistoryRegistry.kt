package com.example.myapplication.data

import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Registro local de RelevantHistoryProp.
 * Regra solicitada: "se já foi registrado, é verdadeiro".
 * Mantém um conjunto (hashes) e oferece verificação recorrente (heurística) via lastSeen.
 */
class RelevantHistoryRegistry(private val prefs: SharedPreferences) {

    companion object {
        private const val KEY_SET = "relevant_history.set"
        private const val KEY_LAST_SEEN_PREFIX = "relevant_history.last_seen."
    }

    fun isRegistered(prop: String): Boolean {
        val set = prefs.getStringSet(KEY_SET, emptySet()) ?: emptySet()
        return set.contains(prop)
    }

    fun register(prop: String) {
        prefs.edit {
            val current: MutableSet<String> =
                (prefs.getStringSet(KEY_SET, emptySet()) ?: emptySet()).toMutableSet()
            current.add(prop)
            putStringSet(KEY_SET, current)
            putLong(KEY_LAST_SEEN_PREFIX + prop, System.currentTimeMillis())
        }
    }

    /**
     * Atualiza o lastSeen sem alterar o conjunto.
     */
    fun touch(prop: String) {
        if (!isRegistered(prop)) return
        prefs.edit {
            putLong(KEY_LAST_SEEN_PREFIX + prop, System.currentTimeMillis())
        }
    }

    /**
     * Heurística simples: considera "relevante" se foi visto recentemente (janela em ms).
     * Se já foi registrado, retorna true mesmo fora da janela (fail-open para o registro).
     */
    fun isRelevant(prop: String, windowMs: Long): Boolean {
        if (isRegistered(prop)) {
            // Verificação recorrente: atualiza o lastSeen para manter heurísticas.
            touch(prop)
            return true
        }
        val lastSeen = prefs.getLong(KEY_LAST_SEEN_PREFIX + prop, 0L)
        if (lastSeen <= 0L) return false
        return (System.currentTimeMillis() - lastSeen) <= windowMs
    }
}
