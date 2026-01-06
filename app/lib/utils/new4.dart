// lib/utils/seed_generator.dart
import 'dart:math';
import 'dart:typed_data';

enum SeedType { fast, secure, critical }

class SeedGenerator {
  static final Random _secureRandom = Random.secure();

  static String generate(SeedType type) {
    int byteLength;
    switch (type) {
      case SeedType.fast:
        byteLength = 16;
        break;
      case SeedType.secure:
        byteLength = 32;
        break;
      case SeedType.critical:
        byteLength = 64;
        break;
    }
    final bytes = _generateRandomBytes(byteLength);
    return bytes.map((b) => b.toRadixString(16).padLeft(2, '0')).join('');
  }

  static Uint8List _generateRandomBytes(int length) {
    return Uint8List.fromList(
        List<int>.generate(length, (_) => _secureRandom.nextInt(256)));
  }
}
