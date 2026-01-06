// In main.dart
import 'package:flutter/foundation.dart'; // for kDebugMode

void main() {
  final repository = AppRepository();

  // ONLY run the self-check in Debug mode
  if (kDebugMode) {
    final checker = ServiceSelfCheck(
      authStream: repository.authStatus,
      healthLoopStream: repository.healthStatusStream,
    );
    checker.start();
  }

  runApp(const MyApp());
}
