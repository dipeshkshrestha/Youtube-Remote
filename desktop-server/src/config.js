import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const DEFAULT_CONFIG_PATH = path.resolve(__dirname, '../config/default.json');

function parsePort(value, fallback) {
  if (value === undefined || value === null || value === '') {
    return fallback;
  }
  const parsed = Number(value);
  if (!Number.isInteger(parsed) || parsed < 0 || parsed > 65535) {
    throw new Error(`Invalid port value: ${value}`);
  }
  return parsed;
}

function parsePositiveInt(value, fallback, name) {
  if (value === undefined || value === null || value === '') {
    return fallback;
  }
  const parsed = Number(value);
  if (!Number.isInteger(parsed) || parsed <= 0) {
    throw new Error(`Invalid ${name} value: ${value}`);
  }
  return parsed;
}

function parseCliArgs(argv = process.argv.slice(2)) {
  const result = {};
  for (const arg of argv) {
    if (arg === '--headless') {
      result.headless = true;
    } else if (arg.startsWith('--port=')) {
      result.port = arg.slice('--port='.length);
    } else if (arg.startsWith('--cdp-port=')) {
      result.cdpPort = arg.slice('--cdp-port='.length);
    } else if (arg.startsWith('--host=')) {
      result.host = arg.slice('--host='.length);
    }
  }
  return result;
}

export function loadConfig(overrides = {}) {
  const raw = fs.readFileSync(DEFAULT_CONFIG_PATH, 'utf8');
  const defaults = JSON.parse(raw);
  const cli = parseCliArgs();

  const headless =
    overrides.headless ??
    cli.headless ??
    (process.env.YT_REMOTE_HEADLESS === 'true');

  const port = parsePort(
    overrides.port ?? cli.port ?? process.env.YT_REMOTE_PORT,
    defaults.port
  );

  const discoveryPort = parsePort(
    overrides.discoveryPort ?? process.env.YT_REMOTE_DISCOVERY_PORT,
    defaults.discoveryPort
  );

  const cdpPort = parsePort(
    overrides.cdpPort ?? cli.cdpPort ?? process.env.YT_REMOTE_CDP_PORT,
    defaults.cdpPort
  );

  const host = String(
    overrides.host ?? cli.host ?? process.env.YT_REMOTE_HOST ?? defaults.host
  ).trim();

  if (!host) {
    throw new Error('Server host cannot be empty.');
  }

  return {
    serverName: overrides.serverName || process.env.YT_REMOTE_SERVER_NAME || os.hostname(),
    host,
    port,
    discoveryPort,
    cdpPort,
    headless,
    allowLocalCompanionUi: headless
      ? false
      : (overrides.allowLocalCompanionUi ?? defaults.allowLocalCompanionUi),
    authTimeoutMs: parsePositiveInt(
      overrides.authTimeoutMs,
      defaults.authTimeoutMs,
      'authTimeoutMs'
    ),
    heartbeatIntervalMs: parsePositiveInt(
      overrides.heartbeatIntervalMs,
      defaults.heartbeatIntervalMs,
      'heartbeatIntervalMs'
    ),
    maxFailedAuthAttempts: parsePositiveInt(
      overrides.maxFailedAuthAttempts,
      defaults.maxFailedAuthAttempts,
      'maxFailedAuthAttempts'
    ),
    authLockoutMs: parsePositiveInt(
      overrides.authLockoutMs,
      defaults.authLockoutMs,
      'authLockoutMs'
    ),
    statusPollIntervalMs: parsePositiveInt(
      overrides.statusPollIntervalMs,
      defaults.statusPollIntervalMs,
      'statusPollIntervalMs'
    )
  };
}
