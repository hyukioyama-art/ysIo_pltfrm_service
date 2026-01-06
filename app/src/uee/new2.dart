// ... imports ...
import 'debug_dashboard.dart'; // Import the new file

class MyApp extends StatelessWidget {
  final PairingService pairingService = PairingService(); // Keep single instance

  MyApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      home: Scaffold(
        body: Stack(
          children: [
            // 1. YOUR ACTUAL APP UI (The layer underneath)
            // This monitors the stream and changes color/text accordingly
            Positioned.fill(
              child: StreamBuilder<ServiceStatus>(
                stream: pairingService.healthStatusStream,
                builder: (context, snapshot) {
                  final status = snapshot.data ?? ServiceStatus.checking;
                  return Center(
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        Icon(Icons.wifi_tethering, size: 80, color: _getColor(
                            status)),
                        Text("System Status: ${status.name.toUpperCase()}",
                            style: const TextStyle(fontSize: 24)),
                      ],
                    ),
                  );
                },
              ),
            ),

            // 2. THE DEBUG CONTROLS (Overlay)
            // Remove this widget before releasing to production!
            Positioned(
              bottom: 0,
              left: 0,
              right: 0,
              child: DebugDashboard(pairingService: pairingService),
            ),
          ],
        ),
      ),
    );
  }

  Color _getColor(ServiceStatus status) {
    switch (status) {
      case ServiceStatus.healthy:
        return Colors.green;
      case ServiceStatus.degraded:
        return Colors.orange;
      case ServiceStatus.down:
        return Colors.red;
      default:
        return Colors.grey;
    }
  }
}
