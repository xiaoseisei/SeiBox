#!/usr/bin/env node

import fs from 'node:fs/promises';
import path from 'node:path';
import process from 'node:process';

const ENTRY_CANDIDATES = ['index.html', 'shell.html', 'game.html', 'main.html'];
const SUPPORTED_TYPES = new Set(['h5', 'flash', 'unity-webgl']);
const SUPPORTED_PERMISSIONS = new Set(['network', 'storage', 'websocket']);
const TEXT_EXTENSIONS = new Set(['.html', '.htm', '.js', '.mjs', '.ts', '.tsx', '.json', '.css', '.txt', '.xml']);

main().catch((error) => {
  console.error(`[ERROR] ${error instanceof Error ? error.message : String(error)}`);
  process.exitCode = 1;
});

async function main() {
  const targetArg = process.argv[2];
  if (!targetArg || targetArg === '--help' || targetArg === '-h') {
    printUsage();
    process.exit(targetArg ? 0 : 1);
  }

  const rootDir = path.resolve(process.cwd(), targetArg);
  const stat = await fs.stat(rootDir).catch(() => null);
  if (!stat || !stat.isDirectory()) {
    throw new Error(`Package directory not found: ${rootDir}`);
  }

  const report = await inspectPackage(rootDir);
  emitReport(report);

  if (report.errors.length > 0) {
    process.exitCode = 1;
    return;
  }

  process.exitCode = 0;
}

async function inspectPackage(rootDir) {
  const errors = [];
  const warnings = [];
  const packageRoot = await resolvePackageRoot(rootDir);
  const manifestPath = path.join(packageRoot.packageRootDir, 'manifest.json');
  const manifestExists = packageRoot.manifestExists;

  let manifest = null;
  if (manifestExists) {
    try {
      const raw = await fs.readFile(manifestPath, 'utf8');
      const parsed = JSON.parse(stripBom(raw));
      if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
        throw new Error('manifest.json must be a JSON object');
      }

      manifest = normalizeManifest(parsed);
      const validationErrors = validateManifest(manifest);
      errors.push(...validationErrors);
    } catch (error) {
      errors.push(`manifest.json parse error: ${error instanceof Error ? error.message : String(error)}`);
    }
  } else {
    warnings.push('manifest.json not found, falling back to legacy detection');
  }

  const detection = await detectPackage(packageRoot.packageRootDir);

  if (!manifest) {
    manifest = {
      name: detection.name,
      version: detection.version,
      type: detection.type,
      entry: detection.entry,
      permissions: detection.permissions,
      containerMinVersion: '0.1.0',
    };
    warnings.push('legacy package inferred from file structure');
  } else {
    if (!manifest.type) {
      manifest.type = detection.type;
      if (manifest.type) {
        warnings.push(`type inferred as ${manifest.type} from entry`);
      }
    }

    if (!manifest.entry) {
      manifest.entry = detection.entry;
      if (manifest.entry) {
        warnings.push(`entry inferred as ${manifest.entry}`);
      }
    }
  }

  if (!manifest.entry) {
    errors.push('entry is required');
  } else {
    const entryExists = await exists(path.join(packageRoot.packageRootDir, manifest.entry));
    if (!entryExists) {
      errors.push(`entry file does not exist: ${manifest.entry}`);
    }
  }

  if (manifest.type && !SUPPORTED_TYPES.has(manifest.type)) {
    errors.push(`type must be one of: ${Array.from(SUPPORTED_TYPES).join(', ')}`);
  }

  if (manifest.permissions?.length) {
    const unknown = manifest.permissions.filter((permission) => !SUPPORTED_PERMISSIONS.has(permission));
    if (unknown.length > 0) {
      errors.push(`unknown permission(s): ${unknown.join(', ')}`);
    }
  }

  if (manifest.entry && !isSafeRelativePath(manifest.entry)) {
    errors.push(`entry must be a safe relative path: ${manifest.entry}`);
  }

  if (manifest.containerMinVersion && !isSemver(manifest.containerMinVersion)) {
    errors.push(`containerMinVersion must be semver: ${manifest.containerMinVersion}`);
  }

  if (!manifest.type) {
    errors.push('type is required');
  }

  return {
    rootDir: packageRoot.packageRootDir,
    manifest,
    detection,
    warnings,
    errors,
    legacy: packageRoot.isLegacyWrapped || !manifestExists,
  };
}

async function detectPackage(rootDir) {
  const rootFiles = await listFiles(rootDir, 2);
  const rootEntries = rootFiles
    .map((file) => path.relative(rootDir, file).replaceAll(path.sep, '/'))
    .filter((relativePath) => !relativePath.includes('/'));

  const entry = ENTRY_CANDIDATES.find((candidate) => rootEntries.includes(candidate)) || '';
  const entryConfidence = entry ? 'high' : 'low';
  const type = await inferTypeFromFiles(rootFiles, rootDir);
  const permissions = await inferPermissions(rootFiles);

  return {
    name: path.basename(rootDir).replace(/\.[^.]+$/, ''),
    version: inferVersion(path.basename(rootDir)),
    entry,
    entryConfidence,
    type,
    permissions,
  };
}

async function inferTypeFromFiles(files, rootDir) {
  const normalized = files.map((file) => path.relative(rootDir, file).replaceAll(path.sep, '/').toLowerCase());
  if (normalized.some((file) => file.endsWith('.swf'))) return 'flash';
  if (normalized.some((file) => file.endsWith('.wasm') || file.endsWith('.data'))) return 'unity-webgl';
  return 'h5';
}

async function inferPermissions(files) {
  const permissions = new Set();

  for (const file of files) {
    const ext = path.extname(file).toLowerCase();
    if (!TEXT_EXTENSIONS.has(ext)) {
      continue;
    }

    const content = await fs.readFile(file, 'utf8').catch(() => '');
    const lower = content.toLowerCase();
    if (lower.includes('websocket')) permissions.add('websocket');
    if (lower.includes('localstorage') || lower.includes('indexeddb')) permissions.add('storage');
    if (lower.includes('fetch(') || lower.includes('xmlhttprequest')) permissions.add('network');
  }

  return Array.from(permissions);
}

function normalizeManifest(parsed) {
  const permissions = Array.isArray(parsed.permissions)
    ? parsed.permissions.map((value) => String(value).trim().toLowerCase()).filter(Boolean)
    : [];

  return {
    name: stringValue(parsed.name),
    version: stringValue(parsed.version),
    type: normalizeType(parsed.type, parsed.entry),
    entry: stringValue(parsed.entry),
    permissions,
    containerMinVersion: stringValue(parsed.containerMinVersion) || '0.1.0',
  };
}

function validateManifest(manifest) {
  const errors = [];
  if (!manifest.name) errors.push('name is required');
  if (!isSemver(manifest.version)) errors.push('version must be semver');
  if (!manifest.type) {
    errors.push('type is required');
  } else if (!SUPPORTED_TYPES.has(manifest.type)) {
    errors.push(`type must be one of: ${Array.from(SUPPORTED_TYPES).join(', ')}`);
  }
  if (!manifest.entry) errors.push('entry is required');
  if (manifest.entry && !isSafeRelativePath(manifest.entry)) {
    errors.push(`entry must be a safe relative path: ${manifest.entry}`);
  }
  for (const permission of manifest.permissions) {
    if (!SUPPORTED_PERMISSIONS.has(permission)) {
      errors.push(`unknown permission: ${permission}`);
    }
  }
  if (manifest.containerMinVersion && !isSemver(manifest.containerMinVersion)) {
    errors.push('containerMinVersion must be semver');
  }
  return errors;
}

async function resolvePackageRoot(rootDir) {
  const rootManifest = path.join(rootDir, 'manifest.json');
  if (await exists(rootManifest)) {
    return {
      packageRootDir: rootDir,
      manifestExists: true,
      isLegacyWrapped: false,
    };
  }

  const subdirs = await listDirectories(rootDir);
  if (subdirs.length === 1) {
    const nestedManifest = path.join(subdirs[0], 'manifest.json');
    if (await exists(nestedManifest)) {
      return {
        packageRootDir: subdirs[0],
        manifestExists: true,
        isLegacyWrapped: true,
      };
    }
  }

  return {
    packageRootDir: rootDir,
    manifestExists: false,
    isLegacyWrapped: false,
  };
}

function normalizeType(rawType, entry) {
  const normalizedType = stringValue(rawType).toLowerCase();
  if (normalizedType) {
    return normalizedType;
  }
  const normalizedEntry = stringValue(entry).toLowerCase();
  if (normalizedEntry.endsWith('.swf')) return 'flash';
  if (normalizedEntry.endsWith('.wasm') || normalizedEntry.endsWith('.data')) return 'unity-webgl';
  if (normalizedEntry.endsWith('.html') || normalizedEntry.endsWith('.htm')) return 'h5';
  return '';
}

function inferVersion(name) {
  const match = name.match(/(\d+\.\d+\.\d+(?:[-+][0-9a-z.-]+)?)/i);
  return match ? match[1] : '0.1.0';
}

function isSafeRelativePath(value) {
  const normalized = value.replaceAll('\\', '/').trim();
  if (!normalized || normalized.startsWith('/') || normalized.startsWith('..')) {
    return false;
  }
  return !normalized.split('/').some((segment) => !segment || segment === '..');
}

function isSemver(value) {
  return /^\d+\.\d+\.\d+(?:[-+][0-9A-Za-z.-]+)?$/.test(String(value));
}

async function listFiles(rootDir, maxDepth = 99) {
  const results = [];
  async function walk(dir, depth) {
    if (depth > maxDepth) return;
    const entries = await fs.readdir(dir, { withFileTypes: true });
    for (const entry of entries) {
      const fullPath = path.join(dir, entry.name);
      if (entry.isDirectory()) {
        await walk(fullPath, depth + 1);
      } else if (entry.isFile()) {
        results.push(fullPath);
      }
    }
  }
  await walk(rootDir, 0);
  return results;
}

async function listDirectories(rootDir) {
  const entries = await fs.readdir(rootDir, { withFileTypes: true });
  return entries
    .filter((entry) => entry.isDirectory())
    .map((entry) => path.join(rootDir, entry.name));
}

async function exists(filePath) {
  return fs.access(filePath).then(() => true).catch(() => false);
}

function emitReport(report) {
  const { manifest, detection, warnings, errors, rootDir, legacy } = report;
  console.log(`[INFO] package: ${rootDir}`);
  console.log(`[INFO] name: ${manifest.name || '-'}  version: ${manifest.version || '-'}  type: ${manifest.type || '-'}`);
  console.log(`[INFO] entry: ${manifest.entry || '-'}  detected: ${detection.entry || '-'} (${detection.entryConfidence})`);
  console.log(`[INFO] permissions: ${(manifest.permissions || []).join(', ') || '-'}`);
  if (legacy) {
    console.log('[WARN] legacy package mode');
  }
  for (const warning of warnings) {
    console.log(`[WARN] ${warning}`);
  }
  for (const error of errors) {
    console.log(`[ERROR] ${error}`);
  }
  if (errors.length === 0) {
    console.log('[OK] package validation passed');
  }
}

function stringValue(value) {
  return value == null ? '' : String(value).trim();
}

function stripBom(text) {
  return text.replace(/^\uFEFF/, '');
}

function printUsage() {
  console.log('Usage: node scripts/seibox-validate.mjs <package-directory>');
  console.log('Checks manifest contract, entry resolution, and basic permission inference.');
}
