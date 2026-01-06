import 'dart:io';
import 'dart:typed_data';
import 'package:encrypt/encrypt.dart' as crypto; // Add encrypt package to pubspec

void main() {
  // 1. The Key & IV (This effectively acts as your "Seed")
  // In a real scenario, keep the Key on your server and send it during Handshake.
  final keyString = 'my32lengthsupersecretkey12345678';
  final ivString = '8bytesiv123456';

  final key = crypto.Key.fromUtf8(keyString);
  final iv = crypto.IV.fromUtf8(ivString);
  final encrypter = crypto.Encrypter(crypto.AES(key));

  // 2. Read the Source Mesh
  final file = File('raw_assets/hero_character.glb');
  final bytes = file.readAsBytesSync();

  // 3. Encrypt
  final encrypted = encrypter.encryptBytes(bytes, iv: iv);

  // 4. Save as .enc file
  File('assets/models/hero_character.enc').writeAsBytesSync(encrypted.bytes);

  print("✅ Mesh encrypted! Copied to assets/models/hero_character.enc");
}
