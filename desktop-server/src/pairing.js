import crypto from 'node:crypto';
import QRCode from 'qrcode';
import { normalizeIp } from './network.js';

function sha256Digest(value) {
  return crypto.createHash('sha256').update(String(value), 'utf8').digest();
}

function constantTimeMatch(expected, candidate) {
  if (typeof expected !== 'string' || typeof candidate !== 'string') {
    return false;
  }
  if (!expected || !candidate) {
    return false;
  }
  return crypto.timingSafeEqual(sha256Digest(expected), sha256Digest(candidate));
}

export class PairingManager {
  constructor({ maxFailedAuthAttempts = 5, authLockoutMs = 60000 } = {}) {
    this.maxFailedAuthAttempts = maxFailedAuthAttempts;
    this.authLockoutMs = authLockoutMs;
    this.failedAttemptsByIp = new Map();
    this.token = '';
    this.pin = '';
    this.createdAt = null;
    this.rotateCredentials();
  }

  rotateCredentials() {
    this.token = crypto.randomBytes(32).toString('hex');
    this.pin = crypto.randomInt(100000, 1000000).toString();
    this.createdAt = new Date().toISOString();
    this.failedAttemptsByIp.clear();
    return {
      pin: this.pin,
      createdAt: this.createdAt
    };
  }

  isLockedOut(remoteIp) {
    const key = normalizeIp(remoteIp) || 'unknown';
    const record = this.failedAttemptsByIp.get(key);
    if (!record || !record.lockedUntil) {
      return { locked: false, retryAfterMs: 0 };
    }
    const remaining = record.lockedUntil - Date.now();
    if (remaining <= 0) {
      this.failedAttemptsByIp.delete(key);
      return { locked: false, retryAfterMs: 0 };
    }
    return { locked: true, retryAfterMs: remaining };
  }

  recordFailure(remoteIp) {
    const key = normalizeIp(remoteIp) || 'unknown';
    const current = this.failedAttemptsByIp.get(key) || { count: 0, lockedUntil: 0 };
    const nextCount = current.count + 1;
    const lockedUntil =
      nextCount >= this.maxFailedAuthAttempts ? Date.now() + this.authLockoutMs : 0;
    this.failedAttemptsByIp.set(key, { count: nextCount, lockedUntil });
    return {
      attempts: nextCount,
      locked: lockedUntil > 0
    };
  }

  clearFailures(remoteIp) {
    const key = normalizeIp(remoteIp) || 'unknown';
    this.failedAttemptsByIp.delete(key);
  }

  authenticate(remoteIp, credentials = {}) {
    const lockState = this.isLockedOut(remoteIp);
    if (lockState.locked) {
      return {
        ok: false,
        code: 'AUTH_RATE_LIMITED',
        error: `Too many failed attempts. Try again in ${Math.ceil(lockState.retryAfterMs / 1000)}s.`
      };
    }

    const tokenCandidate =
      typeof credentials.token === 'string' ? credentials.token.trim() : '';
    const pinCandidate =
      typeof credentials.pin === 'string' ? credentials.pin.trim() : '';

    if (!tokenCandidate && !pinCandidate) {
      return {
        ok: false,
        code: 'AUTH_MISSING_CREDENTIALS',
        error: 'Pairing token or PIN is required.'
      };
    }

    const tokenMatched = tokenCandidate
      ? constantTimeMatch(this.token, tokenCandidate)
      : false;
    const pinMatched = pinCandidate
      ? constantTimeMatch(this.pin, pinCandidate)
      : false;

    if (tokenMatched || pinMatched) {
      this.clearFailures(remoteIp);
      return {
        ok: true,
        method: tokenMatched ? 'token' : 'pin',
        issuedToken: this.token
      };
    }

    const failure = this.recordFailure(remoteIp);
    return {
      ok: false,
      code: failure.locked ? 'AUTH_RATE_LIMITED' : 'AUTH_INVALID_CREDENTIALS',
      error: failure.locked
        ? 'Too many invalid pairing attempts. Temporarily locked.'
        : 'Invalid pairing token or PIN.'
    };
  }

  buildPairingPayload({ host, hosts = [], port, serverName }) {
    return {
      app: 'youtube-remote',
      version: 1,
      host,
      hosts: hosts.length > 0 ? hosts : [host],
      port,
      token: this.token,
      serverName
    };
  }

  async generateQrTerminal(pairingInfo) {
    const serialized = JSON.stringify(this.buildPairingPayload(pairingInfo));
    return QRCode.toString(serialized, { type: 'terminal', small: true });
  }

  async generateQrDataUrl(pairingInfo) {
    const serialized = JSON.stringify(this.buildPairingPayload(pairingInfo));
    return QRCode.toDataURL(serialized, {
      errorCorrectionLevel: 'M',
      margin: 2,
      width: 280,
      color: {
        dark: '#0F172A',
        light: '#FFFFFF'
      }
    });
  }
}
