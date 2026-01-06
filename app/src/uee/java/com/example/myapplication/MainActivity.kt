package com.example.myapplication

import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.example.myapplication.data.BasicAutoExclusionEngine
import com.example.myapplication.data.InMemoryRelationGraph
import com.example.myapplication.data.StandardAccessControlService
import com.example.myapplication.databinding.ActivityMainBinding
import com.example.myapplication.domain.models.NodeStatus
import com.example.myapplication.domain.models.UserNode
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    // Dependency Injection (Manual for this example)
    private val relationGraph = InMemoryRelationGraph()
    private val accessControl = StandardAccessControlService(relationGraph)
    private val autoExclusionEngine = BasicAutoExclusionEngine()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Example of a call to a native method
        binding.sampleText.text = stringFromJNI()

        setupArchitectureDemo()
    }

    private fun setupArchitectureDemo() {
        // Initialize AutoExclusion
        autoExclusionEngine.onNodeStatusChange { node, status ->
            runOnUiThread {
                binding.sampleText.text = "Node ${node.id} status changed to $status"
            }
        }

        // Simulate System Start
        lifecycleScope.launch {
            autoExclusionEngine.startRealTimeVerification()

            // Add a monitored node
            val node = UserNode("node_001", "key_xyz", NodeStatus.ACTIVE, System.currentTimeMillis())
            (autoExclusionEngine as BasicAutoExclusionEngine).monitorNode(node)

            binding.sampleText.append("\nMonitoring Node 001...")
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