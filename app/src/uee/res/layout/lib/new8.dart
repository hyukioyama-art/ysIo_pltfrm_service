// BAD
final String _baseUrl = "https://api.staging.com";

// GOOD (Production)
const String _baseUrl = String.fromEnvironment(
    'API_URL', defaultValue: 'https://api.production.com');