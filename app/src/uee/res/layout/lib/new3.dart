import 'dart:convert';
import 'package:http/http.dart' as http;

class PairingService {
  final String _baseUrl = "https://api.yourbackend.com";

  // The "Single Service Request"
  Future<HandshakeResponse> performHandshake() async {
    final requestPayload = HandshakeRequest(
        apiKey: "YOUR_SECRET_KEY",
        deviceId: "device_001",
        appVersion: "1.0.0"
    );

    try {
      final response = await http.post(
        Uri.parse('$_baseUrl/pair/handshake'),
        headers: {"Content-Type": "application/json"},
        body: jsonEncode(requestPayload.toJson()),
      );

      if (response.statusCode == 200) {
        return HandshakeResponse.fromJson(jsonDecode(response.body));
      } else {
        // Handle server rejection (e.g., 401 Unauthorized)
        return HandshakeResponse(success: false, serviceStatus: 'rejected');
      }
    } catch (e) {
      // Handle network fail
      return HandshakeResponse(success: false, serviceStatus: 'network_error');
    }
  }

  // Helper to kick off the app based on Handshake
  Future<void> initializeApp() async {
    final result = await performHandshake();

    if (result.success && result.streamUrl != null) {
      print("✅ Paired! Token: ${result.sessionToken}");
      print("❤ Service Health: ${result.serviceStatus}");

      // NOW, connect to the stream using the URL provided in the handshake
      // connectToWebSocket(result.streamUrl!);
    } else {
      print("❌ Pairing Failed: ${result.serviceStatus}");
      // Trigger Retry Loop or Show Error Screen
    }
  }
}
