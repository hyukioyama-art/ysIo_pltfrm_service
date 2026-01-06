// Inside the health check loop/stream
print
("[LUP-PING] Checking health at
${DateTime.now()}");

// If status is healthy
print("[LUP-OK] Status: HEALTHY. Latency: ${latency}ms");

// If status changes or errors
print(
"
[LUP-WARN] Status Changed: DEGRADED/DOWN
"
);
