import 'dart:async';
import 'dart:math'; // For simulating data

// 1. Status Enum
enum ServiceStatus { healthy, degraded, down, checking }

// 2. Authentication User Model
class User {
  final String id;
  final String name;

  User(this.id, this.name);
}

// 3. Feed Item Model
class FeedItem {
  final String title;
  final DateTime timestamp;

  FeedItem(this.title, this.timestamp);
}

class AppRepository {
  // --- A. Live Authentication Stream ---
  // In reality, this comes from Firebase.instance.authStateChanges()
  final StreamController<User?> _authController = StreamController<User?>();

  Stream<User?> get authStatus => _authController.stream;

  AppRepository() {
    // Simulate initial login
    _authController.add(User("123", "Yukio"));
  }

  void logout() {
    _authController.add(null);
  }

  // --- B. Health Service Status Loop Check ---
  // Pings a server every 5 seconds to check status
  Stream<ServiceStatus> get healthStatusStream async* {
    yield ServiceStatus.checking;

    // Create a periodic loop
    yield* Stream.periodic(const Duration(seconds: 5), (_) {
      return _mockPingServer();
    }).asyncMap((event) async => await event);
  }

  Future<ServiceStatus> _mockPingServer() async {
    // Simulate network call
    await Future.delayed(const Duration(milliseconds: 500));
    // Randomly return status for demo purposes
    final random = Random().nextInt(10);
    if (random > 8) return ServiceStatus.down;
    if (random > 6) return ServiceStatus.degraded;
    return ServiceStatus.healthy;
  }

  // --- C. Data Streaming (Single Feed) ---
  // Simulates a WebSocket receiving new data
  Stream<List<FeedItem>> get feedStream async* {
    List<FeedItem> currentItems = [];

    // Emits a new list every 2 seconds
    yield* Stream.periodic(const Duration(seconds: 2), (i) {
      currentItems.insert(0, FeedItem("New Event #$i", DateTime.now()));
      return currentItems;
    });
  }
}
