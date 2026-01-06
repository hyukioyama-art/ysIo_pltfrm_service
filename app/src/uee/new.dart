// lib/debug_dashboard.dart
import 'dart:async';
import 'package:flutter/material.dart';
import 'services/pairing_service.dart'; // Import your actual service

class DebugDashboard extends StatefulWidget {
  final PairingService pairingService;

  const DebugDashboard({super.key, required this.pairingService});

  @override
  State<DebugDashboard> createState() => _DebugDashboardState();
}

class _DebugDashboardState extends State<DebugDashboard> {
  @override
  Widget build(BuildContext context) {
    return Card(
      color: Colors.grey[900],
      margin: const EdgeInsets.all(16),
      child: Padding(
        padding: const EdgeInsets.all(16.0),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text("🛠 UI STATE SIMULATOR",
                style: TextStyle(
                    color: Colors.white, fontWeight: FontWeight.bold)),
            const Divider(color: Colors.white54),

            // TEST 1: Simulate Healthy Connection
            _buildActionBtn("🟢 Force Healthy", Colors.green, () {
              // Inject 'Healthy' status into the stream manually
              // Note: You might need to make _statusController public or add a debug method
              widget.pairingService.debugSetStatus(ServiceStatus.healthy);
            }),

            // TEST 2: Simulate degraded/slow network
            _buildActionBtn("🟠 Force Degraded", Colors.orange, () {
              widget.pairingService.debugSetStatus(ServiceStatus.degraded);
            }),

            // TEST 3: Simulate Server Crash/Offline
            _buildActionBtn("🔴 Force Down", Colors.red, () {
              widget.pairingService.debugSetStatus(ServiceStatus.down);
            }),

            // TEST 4: Simulate Loading/Handshake
            _buildActionBtn("UNKNOWN / LOADING", Colors.blue, () {
              widget.pairingService.debugSetStatus(ServiceStatus.checking);
            }),
          ],
        ),
      ),
    );
  }

  Widget _buildActionBtn(String label, Color color, VoidCallback onTap) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 4),
      child: ElevatedButton(
        style: ElevatedButton.styleFrom(
            backgroundColor: color,
            foregroundColor: Colors.white,
            minimumSize: const Size(double.infinity, 40)
        ),
        onPressed: onTap,
        child: Text(label),
      ),
    );
  }
}
