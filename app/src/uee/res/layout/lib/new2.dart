// handshake_model.dart

class HandshakeRequest {
  final String apiKey;
  final String deviceId;
  final String appVersion;

  HandshakeRequest({
    required this.apiKey,
    required this.deviceId,
    required this.appVersion
  });

  Map<String, dynamic> toJson() =>
      {
        'apiKey': apiKey,
        'deviceId': deviceId,
        'version': appVersion,
        'timestamp': DateTime.now().toIso8601String(),
      };
}

class HandshakeResponse {
  final bool success;
  final String? sessionToken;
  final String? streamUrl; // The WebSocket URL to connect to next
  final String serviceStatus; // "healthy", "maintenance", etc.
  final Map<String, dynamic>? initialData; // Instant feed data

  HandshakeResponse({
    required this.success,
    this.sessionToken,
    this.streamUrl,
    this.serviceStatus = 'unknown',
    this.initialData,
  });

  factory HandshakeResponse.fromJson(Map<String, dynamic> json) {
    return HandshakeResponse(
      success: json['success'] ?? false,
      sessionToken: json['token'],
      streamUrl: json['stream_url'],
      serviceStatus: json['status'] ?? 'unknown',
      initialData: json['bootstrap_data'],
    );
  }
}
