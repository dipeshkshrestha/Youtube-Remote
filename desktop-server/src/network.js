import net from 'node:net';
import os from 'node:os';

const VIRTUAL_INTERFACE_PATTERN =
  /(vethernet|virtualbox|vmware|vbox|docker|wsl|hyper-v|tailscale|zerotier|hamachi|loopback|tun|tap)/i;

const PREFERRED_LAN_INTERFACE_PATTERN =
  /(wi-?fi|wlan|wireless|ethernet|eth|en\d+|enp|wlp)/i;

export function normalizeIp(address) {
  if (typeof address !== 'string') {
    return '';
  }
  let cleaned = address.trim();
  const zoneIndex = cleaned.indexOf('%');
  if (zoneIndex !== -1) {
    cleaned = cleaned.slice(0, zoneIndex);
  }
  if (cleaned.startsWith('::ffff:')) {
    cleaned = cleaned.slice('::ffff:'.length);
  }
  return cleaned;
}

function parseIpv4Octets(ip) {
  if (net.isIPv4(ip) === false) {
    return null;
  }
  return ip.split('.').map((part) => Number(part));
}

export function isLoopbackAddress(address) {
  const ip = normalizeIp(address);
  if (!ip) {
    return false;
  }
  if (ip === '::1') {
    return true;
  }
  const octets = parseIpv4Octets(ip);
  return octets !== null && octets[0] === 127;
}

export function isPrivateIpv4(ip) {
  const octets = parseIpv4Octets(ip);
  if (!octets) {
    return false;
  }
  const [a, b] = octets;
  if (a === 10) return true;
  if (a === 172 && b >= 16 && b <= 31) return true;
  if (a === 192 && b === 168) return true;
  if (a === 169 && b === 254) return true; // Link-local IPv4
  if (a === 127) return true; // Loopback
  return false;
}

export function isLocalNetworkAddress(address) {
  const ip = normalizeIp(address);
  if (!ip) {
    return false;
  }
  if (net.isIPv4(ip)) {
    return isPrivateIpv4(ip);
  }
  if (net.isIPv6(ip)) {
    const lower = ip.toLowerCase();
    if (lower === '::1') return true;
    // Link-local fe80::/10
    if (
      lower.startsWith('fe8') ||
      lower.startsWith('fe9') ||
      lower.startsWith('fea') ||
      lower.startsWith('feb')
    ) {
      return true;
    }
    // Unique local address fc00::/7 (fc.. or fd..)
    if (lower.startsWith('fc') || lower.startsWith('fd')) {
      return true;
    }
  }
  return false;
}

function scoreInterface(name, address) {
  let score = 0;
  if (PREFERRED_LAN_INTERFACE_PATTERN.test(name)) score += 40;
  if (VIRTUAL_INTERFACE_PATTERN.test(name)) score -= 100;

  if (address.startsWith('192.168.')) score += 30;
  else if (address.startsWith('10.')) score += 20;
  else if (address.startsWith('172.')) score += 15;
  else if (address.startsWith('169.254.')) score -= 50;

  return score;
}

export function getLocalIpv4Addresses(interfaces = os.networkInterfaces()) {
  const candidates = [];

  for (const [name, entries] of Object.entries(interfaces)) {
    if (!Array.isArray(entries)) continue;
    for (const entry of entries) {
      if (!entry || entry.internal) continue;
      if (entry.family !== 'IPv4' && entry.family !== 4) continue;
      if (!isPrivateIpv4(entry.address)) continue;
      candidates.push({
        interfaceName: name,
        address: entry.address,
        netmask: entry.netmask,
        score: scoreInterface(name, entry.address)
      });
    }
  }

  candidates.sort((a, b) => b.score - a.score);
  return candidates;
}

export function getPrimaryLanIp(interfaces = os.networkInterfaces()) {
  const list = getLocalIpv4Addresses(interfaces);
  return list.length > 0 ? list[0].address : '127.0.0.1';
}
