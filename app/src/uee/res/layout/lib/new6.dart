import 'dart:async';

// Enum to track the state of our test
enum TestStage { waitingForHandshake, verifyingLoop, complete, failed }

class ServiceSelfCheck {
  final Stream<dynamic> _authStream;
  final Stream<dynamic> _healthLoopStream;

  TestStage _stage = TestStage.waitingForHandshake;
  int _loopCount = 0;
  final int _requiredLoopSamples = 3; // How many health pings to verify
  DateTime? _lastPingTime;

  ServiceSelfCheck({
    required Stream<dynamic> authStream,
    required Stream<dynamic> healthLoopStream,
  })
      : _authStream = authStream,
        _healthLoopStream = healthLoopStream;

  void start() {
    print("\n🔵 STARTING SELF-CHECK DIAGNOSTIC...");

    // 1. Monitor Authentication (Handshake)
    _authStream.listen((user) {
      if (_stage == TestStage.waitingForHandshake) {
        if (user != null) {
          print("✅ [PASS] Handshake / Auth received user object.");
          _stage = TestStage.verifyingLoop;
          print("🔵 Waiting for $_requiredLoopSamples health loop samples...");
        } else {
          _fail("Received null user during handshake phase.");
        }
      }
    }, onError: (e) => _fail("Auth stream error: $e"));

    // 2. Monitor Health Loop Consistency
    _healthLoopStream.listen((status) {
      if (_stage == TestStage.verifyingLoop) {
        final now = DateTime.now();
        _loopCount++;

        // Measure Interval Consistency
        if (_lastPingTime != null) {
          final diff = now
              .difference(_lastPingTime!)
              .inMilliseconds;
          print(
              "   ... Loop sample #$_loopCount (Interval: ${diff}ms) - Status: $status");

          // Check for severe lag (e.g., > 1000ms variance from expected)
          // Adjust threshold based on your loop timer (e.g. 5000ms)
          if (diff > 6000 || diff < 100) {
            print("⚠️ [WARN] irregular loop timing detected.");
          }
        } else {
          print(
              "   ... Loop sample #$_loopCount (First ping) - Status: $status");
        }

        _lastPingTime = now;

        if (_loopCount >= _requiredLoopSamples) {
          _complete();
        }
      }
    }, onError: (e) => _fail("Health stream error: $e"));

    // Safety Timeout: Fail if tests don't complete in 20 seconds
    Future.delayed(const Duration(seconds: 20), () {
      if (_stage != TestStage.complete && _stage != TestStage.failed) {
        _fail("TIMEOUT: Service did not stabilize within 20 seconds.");
      }
    });
  }

  void _complete() {
    _stage = TestStage.complete;
    print("\n============================================");
    print("🟢 SELF-CHECK RESULT: PASS");
    print("   1. Handshake verified.");
    print("   2. Health loop consistent for $_requiredLoopSamples cycles.");
    print("============================================\n");
  }

  void _fail(String reason) {
    _stage = TestStage.failed;
    print("\n============================================");
    print("🔴 SELF-CHECK RESULT: FAIL");
    print("   Reason: $reason");
    print("============================================\n");
  }
}
