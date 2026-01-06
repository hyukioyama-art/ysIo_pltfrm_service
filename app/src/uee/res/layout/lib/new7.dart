// main.dart or your root widget

void main() {
  // 1. Initialize your repository/services
  final repository = AppRepository();

  // 2. RUN THE SELF-CHECK
  // Pass your actual streams to the checker
  final checker = ServiceSelfCheck(
    authStream: repository.authStatus,
    healthLoopStream: repository.healthStatusStream,
  );

  // This runs in the background while your app starts
  checker.start();

  // 3. Run the app as normal
  runApp(const MyApp());
}
