// lib/services/pairing_service.dart
import 'dart:async';
import 'dart:convert';
import 'package:http/http.dart' as http;
import '../src/uee/res/models/handshake_model.dart';
import '../src/uee/res/utils/seed_generator.dart';

// Enum for UI status
enum ServiceStatus { healthy, degraded, down, checking }

class PairingService {
  // Use environment variables for production safety
  static const String _baseUrl = String.fromEnvironment(
      'API_URL', defaultValue: 'https://api.example.com');

  // Controllers to expose data to the UI
  final StreamController<ServiceStatus> _statusController = StreamController<
      ServiceStatus>.broadcast();

  Stream<ServiceStatus> get healthStatusStream => _statusController.stream;

  // 1. ATOMIC HANDSHAKE
  Future<HandshakeResponse> performHandshake() async {
    final payload = HandshakeRequest(
      apiKey: "YOUR_SECRET_KEY",
      deviceId: "device_001",
      appVersion: "1.0.0",
      nonce: SeedGenerator.generate(SeedType.secure),
      sessionId: SeedGenerator.generate(SeedType.fast),
    );

    print("[HS-REQ] Initiating Handshake...");

    try {
      // START MOCK RESPONSE (Remove this block when using real server)
      await Future.delayed(const Duration(seconds: 1));
      return HandshakeResponse(
          success: true,
          sessionToken: "mock_token_123",
          streamUrl: "wss://mock",
          serviceStatus: "healthy"
      );
      // END MOCK RESPONSE

      /* UNCOMMENT THIS FOR REAL SERVER
      final response = await http.post(
        Uri.parse('$_baseUrl/pair/handshake'),
        headers: {"Content-Type": "application/json"},
        body: jsonEncode(payload.toJson()),
      );
      
      if (response.statusCode == 200) {
        return HandshakeResponse.fromJson(jsonDecode(response.body));
      } else {
        return HandshakeResponse(success: false, serviceStatus: 'rejected');
      }
      */
    } catch (e) {
      print("[HS-ERR] $e");
      return HandshakeResponse(success: false, serviceStatus: 'network_error');
    }
  }

  // 2. START THE LOOP
  void startHealthLoop() {
    print("[LUP] Starting health loop...");
    // Update immediately
    _statusController.add(ServiceStatus.healthy);

    // Loop every 30 seconds (Safe for production)
    Timer.periodic(const Duration(seconds: 30), (timer) {
      print("[LUP-PING] Checking health at ${DateTime.now()}");
      // Simulate check logic here
      _statusController.add(ServiceStatus.healthy);
    });
  }
}
