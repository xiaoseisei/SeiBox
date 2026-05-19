class LaunchResource {
  const LaunchResource({
    required this.resourceId,
    required this.packageUrl,
    required this.md5,
    required this.sizeBytes,
  });

  factory LaunchResource.fromJson(Map<String, dynamic> json) {
    return LaunchResource(
      resourceId: (json['resourceId'] as num?)?.toInt(),
      packageUrl: json['packageUrl'] as String?,
      md5: json['md5'] as String?,
      sizeBytes: (json['sizeBytes'] as num?)?.toInt(),
    );
  }

  final int? resourceId;
  final String? packageUrl;
  final String? md5;
  final int? sizeBytes;
}

class LaunchManifestBundle {
  const LaunchManifestBundle({
    required this.url,
    required this.hash,
    required this.size,
  });

  factory LaunchManifestBundle.fromJson(Map<String, dynamic> json) {
    return LaunchManifestBundle(
      url: json['url'] as String? ?? '',
      hash: json['hash'] as String? ?? '',
      size: (json['size'] as num?)?.toInt(),
    );
  }

  final String url;
  final String hash;
  final int? size;
}

class LaunchManifestChunk {
  const LaunchManifestChunk({
    required this.name,
    required this.url,
    required this.hash,
    required this.critical,
  });

  factory LaunchManifestChunk.fromJson(Map<String, dynamic> json) {
    return LaunchManifestChunk(
      name: json['name'] as String? ?? '',
      url: json['url'] as String? ?? '',
      hash: json['hash'] as String? ?? '',
      critical: json['critical'] as bool? ?? false,
    );
  }

  final String name;
  final String url;
  final String hash;
  final bool critical;
}

class LaunchManifest {
  const LaunchManifest({
    required this.gameId,
    required this.version,
    required this.shellUrl,
    required this.shell,
    required this.mainBundle,
    required this.chunks,
    required this.preload,
    required this.manifestUrl,
  });

  factory LaunchManifest.fromJson(Map<String, dynamic> json) {
    return LaunchManifest(
      gameId: (json['gameId'] as num).toInt(),
      version: json['version'] as String? ?? '',
      shellUrl: json['shellUrl'] as String? ?? '',
      shell: json['shell'] as String? ?? '',
      mainBundle: LaunchManifestBundle.fromJson(
        Map<String, dynamic>.from(json['mainBundle'] as Map),
      ),
      chunks: (json['chunks'] as List<dynamic>? ?? const [])
          .map((item) => LaunchManifestChunk.fromJson(Map<String, dynamic>.from(item as Map)))
          .toList(),
      preload: (json['preload'] as List<dynamic>? ?? const []).map((item) => item.toString()).toList(),
      manifestUrl: json['manifestUrl'] as String? ?? '',
    );
  }

  final int gameId;
  final String version;
  final String shellUrl;
  final String shell;
  final LaunchManifestBundle mainBundle;
  final List<LaunchManifestChunk> chunks;
  final List<String> preload;
  final String manifestUrl;
}

class LaunchSession {
  const LaunchSession({
    required this.gameId,
    required this.sessionId,
    required this.shellUrl,
    required this.manifestUrl,
    required this.version,
    required this.entryMode,
    required this.startupMode,
    required this.cachePolicy,
    required this.mainPackageVersion,
    required this.mainPackageHash,
    required this.preloadAssets,
    required this.resource,
  });

  factory LaunchSession.fromJson(Map<String, dynamic> json) {
    return LaunchSession(
      gameId: (json['gameId'] as num).toInt(),
      sessionId: json['sessionId'] as String? ?? '',
      shellUrl: json['shellUrl'] as String? ?? json['launchUrl'] as String? ?? '',
      manifestUrl: json['manifestUrl'] as String? ?? '',
      version: json['version'] as String? ?? '',
      entryMode: json['entryMode'] as String? ?? '',
      startupMode: json['startupMode'] as String? ?? '',
      cachePolicy: json['cachePolicy'] as String? ?? '',
      mainPackageVersion: json['mainPackageVersion'] as String? ?? '',
      mainPackageHash: json['mainPackageHash'] as String? ?? '',
      preloadAssets: (json['preloadAssets'] as List<dynamic>? ?? const []).map((item) => item.toString()).toList(),
      resource: json['resource'] == null
          ? null
          : LaunchResource.fromJson(Map<String, dynamic>.from(json['resource'] as Map)),
    );
  }

  final int gameId;
  final String sessionId;
  final String shellUrl;
  final String manifestUrl;
  final String version;
  final String entryMode;
  final String startupMode;
  final String cachePolicy;
  final String mainPackageVersion;
  final String mainPackageHash;
  final List<String> preloadAssets;
  final LaunchResource? resource;

  String get launchUrl => shellUrl;
}
