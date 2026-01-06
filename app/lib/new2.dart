// lib/main.dart
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import '../src/uee/res/layout/services/pairing_service.dart';
import '../src/uee/res/layout/services/service_consistency_check.dart';

void main() {
  final pairingService = PairingService();

  // ONLY run self-check in debug mode
  if (kDebugMode) {
    final checker = ServiceSelfCheck(pairingService);
    checker.start();
  } else {
    // In production, just start the app flow normally
    pairingService.performHandshake().then((result) {
      if (result.success) pairingService.startHealthLoop();
    });
  }

  runApp(const MyApp());
}

class MyApp extends StatelessWidget {
  const MyApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      home: Scaffold(
        appBar: AppBar(title: const Text("Production Launch")),
        body: const Center(
          child: Text("Check your run console for Diagnostic Logs"),
        ),
      ),
    );
  }
}
