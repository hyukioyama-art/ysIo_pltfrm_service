package com.example.myapplication

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.myapplication.data.exclusion.BasicAutoExclusionEngine
import com.example.myapplication.data.relationships.InMemoryRelationGraph
import com.example.myapplication.data.auth.MockAuthService
import com.example.myapplication.data.RelevantHistoryRegistry
import com.example.myapplication.data.health.ServiceHealthClient
import com.example.myapplication.databinding.ActivityMainBinding
import com.example.myapplication.domain.auth.Credentials
import com.example.myapplication.domain.nodes.NodeStatus
import com.example.myapplication.domain.nodes.UserNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    // Dependency Injection (Manual for this example)
    private val autoExclusionEngine = BasicAutoExclusionEngine()

    private val authService = MockAuthService()
    private val healthClient = ServiceHealthClient()

    private var currentTokenValue: String? = null
    private var currentTokenExpiresAt: Long? = null

    private val prefs by lazy { getSharedPreferences("visual_verify", MODE_PRIVATE) }
    private val registry by lazy { RelevantHistoryRegistry(prefs) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Native demo marker
        binding.sampleText.text = getString(R.string.vv_ready) + "\n" + stringFromJNI()

        setupUi()
        setupArchitectureDemo()
    }

    private fun setupUi() {
        val savedHost = prefs.getString("host", getString(R.string.vv_host_hint)) ?: getString(R.string.vv_host_hint)
        binding.etHost.setText(savedHost)
        updateResolvedHost(savedHost)

        binding.etHost.doAfterTextChanged {
            updateResolvedHost(it?.toString().orEmpty())
        }

        binding.btnSaveHost.setOnClickListener {
            val host = binding.etHost.text?.toString().orEmpty().trim()
            prefs.edit().putString("host", host).apply()
            log(getString(R.string.vv_log_host_saved, host))
            updateResolvedHost(host)
        }

        binding.btnAuth.setOnClickListener {
            lifecycleScope.launch {
                // Mock: aceita qualquer credencial não vazia (nonce efêmero de sessão local)
                val ephemeralSessionNonce = java.util.UUID.randomUUID().toString()
                val token = authService.authenticate(
                    Credentials(
                        identifier = "user",
                        secret = ephemeralSessionNonce
                    )
                )

                if (token == null) {
                    currentTokenValue = null
                    currentTokenExpiresAt = null
                    binding.tvToken.text = getString(R.string.vv_not_authenticated)
                    binding.tvTokenMeta.text = getString(R.string.vv_expires_dash)
                    log(getString(R.string.vv_log_auth_failed))
                    return@launch
                }

                currentTokenValue = token.value
                currentTokenExpiresAt = token.expiresAt

                binding.tvToken.text = maskToken(token.value)
                binding.tvTokenMeta.text = getString(R.string.vv_expires_at, token.expiresAt)
                log(getString(R.string.vv_log_auth_ok))
            }
        }

        binding.btnCopyToken.setOnClickListener {
            val token = currentTokenValue
            if (token.isNullOrBlank()) {
                log(getString(R.string.vv_log_no_token))
                return@setOnClickListener
            }
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("idToken", token))
            log(getString(R.string.vv_log_token_copied))
        }

        binding.btnCheckHealth.setOnClickListener {
            val host = binding.etHost.text?.toString().orEmpty().trim()
            checkHealth(host)
        }

        // Estado inicial
        binding.tvHealth.text = getString(R.string.vv_status_checking)
        binding.tvLatency.text = getString(R.string.vv_latency_dash)
        binding.tvHttp.text = getString(R.string.vv_http_dash)
        binding.tvToken.text = getString(R.string.vv_not_authenticated)
        binding.tvTokenMeta.text = getString(R.string.vv_expires_dash)
    }

    private fun updateResolvedHost(host: String) {
        val normalized = host.trim().removeSuffix("/")
        binding.tvResolvedHost.text = if (normalized.isBlank()) {
            getString(R.string.vv_resolved_prefix)
        } else {
            getString(R.string.vv_resolved_value, normalized)
        }
    }

    private fun relevantHistoryPropForCurrentSession(host: String): String {
        // “prop” determinística por host+usuário (não contém segredo). Se já registrada, é true.
        val user = "user"
        return "rhp|$user|${host.trim().lowercase()}"
    }

    private fun checkHealth(host: String) {
        binding.tvHealth.text = getString(R.string.vv_status_checking)
        binding.tvLatency.text = getString(R.string.vv_latency_dash)
        binding.tvHttp.text = getString(R.string.vv_http_dash)

        val token = currentTokenValue
        val rhp = relevantHistoryPropForCurrentSession(host)

        // Regra: "se já foi registrado, é verdadeiro". Se não registrado, registra e bloqueia a primeira chamada.
        if (!registry.isRegistered(rhp)) {
            registry.register(rhp)
            binding.tvHealth.text = getString(R.string.vv_status_unauthorized)
            log(getString(R.string.vv_log_rhp_registered))
            log(getString(R.string.vv_log_missing_rhp))
            return
        }

        // Verificação recorrente (heurística): deve estar "relevante" dentro da janela
        // (mantém true se registrado, por requisito). Aqui apenas loga para auditoria.
        registry.isRelevant(rhp, windowMs = 15 * 60 * 1000L)

        lifecycleScope.launch(Dispatchers.IO) {
            val result = healthClient.check(
                baseUrl = host,
                path = "/health",
                bearerToken = token,
                relevantHistoryProp = rhp,
            )

            launch(Dispatchers.Main) {
                binding.tvLatency.text = getString(R.string.vv_latency_ms, result.latencyMs)
                binding.tvHttp.text = getString(
                    R.string.vv_http_code,
                    if (result.httpCode < 0) "—" else result.httpCode.toString()
                )
                binding.tvResolvedHost.text = getString(R.string.vv_resolved_value, result.resolvedUrl)

                binding.tvHealth.text = when {
                    result.ok -> getString(R.string.vv_status_healthy)
                    result.httpCode == 401 || result.httpCode == 403 -> getString(R.string.vv_status_unauthorized)
                    else -> getString(R.string.vv_status_down)
                }

                if (result.error != null) {
                    log(getString(R.string.vv_log_health_err, result.error ?: "erro"))
                } else {
                    log(getString(R.string.vv_log_health_ok, result.ok.toString(), result.httpCode, result.latencyMs))
                }
            }
        }
    }

    private fun maskToken(token: String): String {
        if (token.length <= 12) return token
        val head = token.take(6)
        val tail = token.takeLast(6)
        return "$head…$tail"
    }

    private fun log(msg: String) {
        val current = binding.sampleText.text?.toString().orEmpty()
        binding.sampleText.text = if (current.isBlank()) msg else "$current\n$msg"
    }

    private fun setupArchitectureDemo() {
        autoExclusionEngine.onNodeStatusChange { node, status ->
            runOnUiThread {
                log(getString(R.string.vv_log_node_status, node.id, status.toString()))
            }
        }

        lifecycleScope.launch {
            autoExclusionEngine.startRealTimeVerification()

            val node = UserNode("node_001", "key_xyz", NodeStatus.ACTIVE, System.currentTimeMillis())
            autoExclusionEngine.monitorNode(node)

            log(getString(R.string.vv_log_monitoring))
        }
    }

    /**
     * A native method that is implemented by the 'myapplication' native library,
     * which is packaged with this application.
     */
    external fun stringFromJNI(): String

    companion object {
        // Used to load the 'myapplication' library on application startup.
        init {
            System.loadLibrary("myapplication")
        }
    }
}