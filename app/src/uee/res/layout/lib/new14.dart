

class PairingService {

  Future<HandshakeRequest> createSecurePayload() async {
    // 1. Generate a "nonce" (number used once) for replay protection
    final String requestNonce = SeedGenerator.generate(SeedType.secure);

    // 2. Generate a temporary session ID for this specific handshake attempt
    final String tempSessionId = SeedGenerator.generate(SeedType.fast);

    return HandshakeRequest(
        apiKey: "YOUR_API_KEY",
        deviceId: "device_001",
        nonce: requestNonce, // Add this field to your model
        sessionId: tempSessionId, appVersion: ''
    );
  }
}

mixin HandshakeRequest {
}
