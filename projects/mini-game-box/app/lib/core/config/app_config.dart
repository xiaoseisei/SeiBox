import 'app_config_stub.dart'
    if (dart.library.html) 'app_config_web.dart';

class AppConfig {
  static String get apiBaseUrl => resolveApiBaseUrl();

  static bool get preferRemoteData => resolvePreferRemoteData();
}
