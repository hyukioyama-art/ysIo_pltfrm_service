import 'dart:typed_data';
import 'package:flutter/services.dart' show rootBundle;
import 'package:encrypt/encrypt.dart' as crypto;

class SecureAssetLoader {

  /// Loads an encrypted mesh from assets and returns raw bytes
  static Future<Uint8List> loadSecureMesh(String assetPath,
      String keyString) async {
    try {
      // 1. Load the encrypted binary blob from the APK
      final encryptedData = await rootBundle.load(assetPath);
      final encryptedBytes = encryptedData.buffer.asUint8List();

      // 2. Setup Decrypter (Must match the encryption script)
      final key = crypto.Key.fromUtf8(keyString);
      final iv = crypto.IV.fromUtf8(
          '8bytesiv123456'); // Ideally, fetch IV from server too
      final encrypter = crypto.Encrypter(crypto.AES(key));

      // 3. Decrypt in Memory
      // The decrypted data now lives in RAM, never saved to disk
      final decrypted = encrypter.decryptBytes(
          crypto.Encrypted(encryptedBytes),
          iv: iv
      );

      return Uint8List.fromList(decrypted);
    } catch (e) {
      print("❌ Failed to decrypt mesh: $e");
      throw Exception("Security Violation: Unable to load asset.");
    }
  }
}
