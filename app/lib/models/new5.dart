// lib/models/handshake_model.dart

class HandshakeRequest {
  final String apiKey;
  final String deviceId;
  final String appVersion;
  final String nonce;
  final String sessionId;

  HandshakeRequest({
    required this.apiKey,
    required this.deviceId,
    required this.appVersion,
    required this.nonce,
    required this.sessionId,
  });

  Map<String, dynamic> toJson() =>
      {
        'apiKey': apiKey,
        'deviceId': deviceId,
        'version': appVersion,
        'nonce': nonce,
        'session_id': sessionId,
        'timestamp': DateTime.now().toIso8601String(),
      };
}

class HandshakeResponse {
  final bool success;
  final String? sessionToken;
  final String? streamUrl;
  final String serviceStatus;

  HandshakeResponse({
    required this.success,
    this.sessionToken,
    this.streamUrl,
    this.serviceStatus = 'unknown',
  });

  factory HandshakeResponse.fromJson(Map<String, dynamic> json) {
    return HandshakeResponse(
      success: json['success'] ?? false,
      sessionToken: json['token'],
      streamUrl: json['stream_url'],
      serviceStatus: json['status'] ?? 'unknown',
    );
  }
}
