String resolveApiBaseUrl() {
  const envBaseUrl = String.fromEnvironment(
    'MINIBOX_API_BASE_URL',
    defaultValue: '',
  );
  if (envBaseUrl.isNotEmpty) {
    return envBaseUrl;
  }
  return 'http://127.0.0.1:8080';
}

bool resolvePreferRemoteData() {
  const envPreferRemote = String.fromEnvironment(
    'MINIBOX_PREFER_REMOTE',
    defaultValue: '',
  );
  if (envPreferRemote.isNotEmpty) {
    return envPreferRemote.toLowerCase() == 'true';
  }
  return false;
}
