import 'dart:convert';
import 'dart:math';
import 'dart:typed_data';

enum SeedType {
  fast, // For UI IDs, non-critical session tags (16 bytes)
  secure, // For Authentication tokens, API Keys (32 bytes)
  critical // For Master Secrets, Wallet seeds (64 bytes)
}

class SeedGenerator {
  // Uses the OS's cryptographically secure random number generator
  static final Random _secureRandom = Random.secure();

  /// Generates a secure seed string (Hex encoded) based on the requested type.
  static String generate(SeedType type) {
    int byteLength;

    switch (type) {
      case SeedType.fast:
        byteLength = 16; // 128-bit
        break;
      case SeedType.secure:
        byteLength = 32; // 256-bit (Standard for Auth Tokens)
        break;
      case SeedType.critical:
        byteLength = 64; // 512-bit (Standard for Master Keys)
        break;
    }

    final bytes = _generateRandomBytes(byteLength);
    return _bytesToHex(bytes);
  }

  /// Generates raw random bytes
  static Uint8List _generateRandomBytes(int length) {
    final values = List<int>.generate(
        length, (i) => _secureRandom.nextInt(256));
    return Uint8List.fromList(values);
  }

  /// Converts bytes to a clean Hex string
  static String _bytesToHex(Uint8List bytes) {
    return bytes.map((byte) => byte.toRadixString(16).padLeft(2, '0')).join('');
  }
}
