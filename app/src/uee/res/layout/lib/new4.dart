// Inside performHandshake() before request
print
("[HS-REQ] Initiating Handshake: device_id=device_001 timestamp=
${DateTime.now()}");

// Inside performHandshake() success block
print("[HS-OK] Handshake Success. Token: ${result.sessionToken != null ? 'RECEIVED' : 'NULL'}");
print("[HS-STAT] Initial Service Status: ${result.serviceStatus}");
print("[HS-URL] Stream Endpoint: ${result.streamUrl}");

// Inside performHandshake() failure/catch block
print("[HS-ERR] Handshake Failed. Reason: $error"
);
