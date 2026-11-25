import http from 'node:http';
import { pathToFileURL } from 'node:url';
import express from 'express';
import { loadConfig } from './config.js';
import {
  getLocalIpv4Addresses,
  getPrimaryLanIp,
  isLoopbackAddress
} from './network.js';
import { PairingManager } from './pairing.js';
import { CommandHandler, PROTOCOL_VERSION } from './command-handler.js';
import { WebSocketGateway } from './websocket.js';
import { BrowserManager } from './browser-manager.js';
import { StatusMonitor } from './status-monitor.js';
import { LanDiscoveryResponder } from './discovery.js';

const COMPANION_HTML = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>YouTube Remote - Desktop Server</title>
  <style>
    :root {
      color-scheme: dark;
      --bg: #0b0e14;
      --card: #151a24;
      --border: #263042;
      --text: #f3f6fc;
      --muted: #9aa7bd;
      --accent: #ff2d20;
      --ok: #22c55e;
    }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      background: var(--bg);
      color: var(--text);
      padding: 24px;
    }
    .container {
      max-width: 820px;
      margin: 0 auto;
      display: grid;
      gap: 16px;
    }
    .card {
      background: var(--card);
      border: 1px solid var(--border);
      border-radius: 16px;
      padding: 20px;
    }
    h1, h2 { margin: 0 0 12px; font-weight: 600; }
    h1 { font-size: 22px; display: flex; align-items: center; gap: 10px; }
    h2 { font-size: 16px; color: var(--muted); }
    .badge {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      font-size: 12px;
      padding: 4px 10px;
      border-radius: 999px;
      background: rgba(34, 197, 94, 0.14);
      color: var(--ok);
    }
    .grid {
      display: grid;
      grid-template-columns: 280px 1fr;
      gap: 20px;
      align-items: start;
    }
    @media (max-width: 680px) {
      .grid { grid-template-columns: 1fr; }
    }
    .qr-box {
      background: #ffffff;
      border-radius: 12px;
      padding: 12px;
      display: flex;
      justify-content: center;
      align-items: center;
    }
    .qr-box img { width: 240px; height: 240px; display: block; }
    .row {
      display: flex;
      justify-content: space-between;
      padding: 8px 0;
      border-bottom: 1px solid var(--border);
      gap: 12px;
    }
    .row:last-child { border-bottom: none; }
    .label { color: var(--muted); font-size: 14px; }
    .value { font-family: ui-monospace, SFMono-Regular, Consolas, monospace; font-size: 14px; }
    .pin { font-size: 24px; font-weight: 700; letter-spacing: 4px; color: #ffffff; }
    button {
      background: var(--accent);
      color: #fff;
      border: none;
      border-radius: 10px;
      padding: 10px 16px;
      font-weight: 600;
      cursor: pointer;
    }
    button.secondary {
      background: #232b3b;
      color: var(--text);
    }
    .device-item {
      display: flex;
      justify-content: space-between;
      align-items: center;
      padding: 10px 0;
      border-bottom: 1px solid var(--border);
    }
    .device-item:last-child { border-bottom: none; }
    .hint {
      margin-top: 10px;
      padding: 12px;
      border-radius: 10px;
      background: rgba(245, 158, 11, 0.12);
      border: 1px solid rgba(245, 158, 11, 0.35);
      color: #fcd34d;
      font-size: 13px;
      line-height: 1.45;
    }
    .actions {
      margin-top: 12px;
      display: flex;
      flex-wrap: wrap;
      gap: 10px;
    }
    .badge.warn {
      background: rgba(245, 158, 11, 0.16);
      color: #fbbf24;
    }
  </style>
</head>
<body>
  <div class="container">
    <div class="card">
      <h1>
        <span>YouTube Remote Desktop Server</span>
        <span class="badge" id="status-badge">Running</span>
      </h1>
      <div class="grid">
        <div class="qr-box">
          <img id="qr-img" alt="Pairing QR Code" />
        </div>
        <div>
          <div class="row"><span class="label">Computer Name</span><span class="value" id="server-name">-</span></div>
          <div class="row"><span class="label">Primary Wi-Fi IP</span><span class="value" id="primary-ip">-</span></div>
          <div class="row"><span class="label">WebSocket Port</span><span class="value" id="server-port">-</span></div>
          <div class="row"><span class="label">Pairing PIN</span><span class="value pin" id="pairing-pin">------</span></div>
          <div class="row"><span class="label">All Local IPv4s</span><span class="value" id="all-ips">-</span></div>
          <div style="margin-top: 16px; display: flex; gap: 10px;">
            <button id="rotate-btn" type="button">Rotate QR &amp; PIN</button>
          </div>
        </div>
      </div>
    </div>
    <div class="card">
      <h1>
        <span>Browser &amp; YouTube Tabs</span>
        <span class="badge warn" id="browser-badge">Checking...</span>
      </h1>
      <div class="row"><span class="label">CDP Port</span><span class="value" id="cdp-port">-</span></div>
      <div class="row"><span class="label">Attached Browser</span><span class="value" id="browser-info">-</span></div>
      <div class="row"><span class="label">Detected Browsers</span><span class="value" id="detected-browsers">-</span></div>
      <div id="browser-guidance" class="hint" style="display: none;"></div>
      <div class="actions" id="browser-actions">
        <button id="refresh-browser-btn" class="secondary" type="button">Check Browser</button>
      </div>
      <h2 style="margin-top: 16px;">Open YouTube Tabs (<span id="tab-count">0</span>)</h2>
      <div id="tab-list">No YouTube tabs detected.</div>
    </div>
    <div class="card">
      <h2>Connected Android Devices (<span id="device-count">0</span>)</h2>
      <div id="device-list">No Android devices connected yet.</div>
    </div>
  </div>
  <script>
    function renderTabs(data) {
      const tabCount = document.getElementById('tab-count');
      const tabList = document.getElementById('tab-list');
      const tabs = data.youtubeTabs || [];
      tabCount.textContent = String(tabs.length);
      tabList.textContent = '';

      if (tabs.length === 0) {
        tabList.textContent = data.browserConnected
          ? 'Browser attached, but no YouTube tab is currently open.'
          : 'Attach a debugging-enabled Chrome or Edge window to discover open YouTube tabs.';
        return;
      }

      for (const tab of tabs) {
        const item = document.createElement('div');
        item.className = 'device-item';

        const info = document.createElement('div');
        const title = document.createElement('div');
        title.textContent = (tab.active ? '[Active] ' : '') + tab.title;
        const sub = document.createElement('div');
        sub.className = 'label';
        sub.textContent = tab.url;
        info.appendChild(title);
        info.appendChild(sub);

        const btn = document.createElement('button');
        btn.className = tab.active ? '' : 'secondary';
        btn.type = 'button';
        btn.textContent = tab.active ? 'Selected' : 'Set Active';
        btn.disabled = Boolean(tab.active);
        btn.addEventListener('click', async () => {
          await fetch('/api/browser/select-tab', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ tabId: tab.tabId })
          });
          await refreshStatus();
        });

        item.appendChild(info);
        item.appendChild(btn);
        tabList.appendChild(item);
      }
    }

    function renderBrowserActions(data) {
      const container = document.getElementById('browser-actions');
      while (container.children.length > 1) {
        container.removeChild(container.lastChild);
      }
      for (const browser of (data.availableBrowsers || [])) {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'secondary';
        btn.textContent = 'Launch Dedicated ' + browser.name;
        btn.addEventListener('click', async () => {
          await fetch('/api/browser/launch', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ browserId: browser.id })
          });
          setTimeout(refreshStatus, 1200);
        });
        container.appendChild(btn);
      }
    }

    async function refreshStatus() {
      const res = await fetch('/api/status');
      const data = await res.json();
      document.getElementById('server-name').textContent = data.serverName;
      document.getElementById('primary-ip').textContent = data.primaryIp;
      document.getElementById('server-port').textContent = String(data.port);
      document.getElementById('pairing-pin').textContent = data.pairingPin;
      document.getElementById('all-ips').textContent = data.localIps.join(', ') || '127.0.0.1';
      document.getElementById('qr-img').src = data.qrDataUrl;
      document.getElementById('device-count').textContent = String(data.connectedDevices.length);

      document.getElementById('cdp-port').textContent = '127.0.0.1:' + String(data.cdpPort);
      const browserBadge = document.getElementById('browser-badge');
      browserBadge.textContent = data.browserConnected ? 'Connected' : 'Not Attached';
      browserBadge.className = data.browserConnected ? 'badge' : 'badge warn';
      document.getElementById('browser-info').textContent = data.browserInfo
        ? data.browserInfo.browser
        : 'Not connected';
      document.getElementById('detected-browsers').textContent =
        (data.availableBrowsers || []).map((b) => b.name).join(', ') || 'None found';

      const guidanceEl = document.getElementById('browser-guidance');
      if (data.guidance) {
        guidanceEl.textContent = data.guidance;
        guidanceEl.style.display = 'block';
      } else {
        guidanceEl.style.display = 'none';
      }

      renderBrowserActions(data);
      renderTabs(data);

      const listEl = document.getElementById('device-list');
      listEl.textContent = '';
      if (data.connectedDevices.length === 0) {
        listEl.textContent = 'No Android devices connected yet.';
        return;
      }
      for (const dev of data.connectedDevices) {
        const item = document.createElement('div');
        item.className = 'device-item';

        const info = document.createElement('div');
        const title = document.createElement('div');
        title.textContent = dev.deviceName + ' (' + dev.remoteIp + ')';
        const sub = document.createElement('div');
        sub.className = 'label';
        sub.textContent = 'Connected: ' + dev.authenticatedAt;
        info.appendChild(title);
        info.appendChild(sub);

        const btn = document.createElement('button');
        btn.className = 'secondary';
        btn.type = 'button';
        btn.textContent = 'Disconnect';
        btn.addEventListener('click', async () => {
          await fetch('/api/clients/' + encodeURIComponent(dev.clientId) + '/disconnect', {
            method: 'POST'
          });
          await refreshStatus();
        });

        item.appendChild(info);
        item.appendChild(btn);
        listEl.appendChild(item);
      }
    }

    document.getElementById('rotate-btn').addEventListener('click', async () => {
      await fetch('/api/pairing/rotate', { method: 'POST' });
      await refreshStatus();
    });

    document.getElementById('refresh-browser-btn').addEventListener('click', async () => {
      await fetch('/api/browser/refresh', { method: 'POST' });
      await refreshStatus();
    });

    refreshStatus();
    setInterval(refreshStatus, 2500);
  </script>
</body>
</html>`;

export async function createDesktopServer(configOverrides = {}) {
  const config = loadConfig(configOverrides);
  const startedAt = new Date().toISOString();

  const pairingManager = new PairingManager({
    maxFailedAuthAttempts: config.maxFailedAuthAttempts,
    authLockoutMs: config.authLockoutMs
  });

  let actualPort = config.port;
  let gateway = null;

  const getNetworkInfo = () => {
    const interfaces = getLocalIpv4Addresses();
    const localIps = interfaces.map((item) => item.address);
    const primaryIp = localIps[0] || getPrimaryLanIp();
    return { primaryIp, localIps };
  };

  const browserManager =
    configOverrides.browserManager ||
    new BrowserManager({
      cdpPort: config.cdpPort
    });

  const getStatusSnapshot = async () => {
    const { primaryIp, localIps } = getNetworkInfo();
    const browserSnapshot = await browserManager.refreshState();
    return {
      serverName: config.serverName,
      protocolVersion: PROTOCOL_VERSION,
      startedAt,
      uptimeSeconds: Math.floor(process.uptime()),
      port: actualPort,
      cdpPort: config.cdpPort,
      primaryIp,
      localIps,
      connectedDevices: gateway ? gateway.getConnectedDevices() : [],
      ...browserSnapshot
    };
  };

  const commandHandler = new CommandHandler({
    serverName: config.serverName,
    getStatusSnapshot,
    browserController: browserManager
  });

  const app = express();
  app.disable('x-powered-by');
  app.use(express.json({ limit: '16kb' }));

  const loopbackOnly = (req, res, next) => {
    if (!isLoopbackAddress(req.socket?.remoteAddress || '')) {
      res.status(403).json({
        error: 'Companion dashboard is restricted to localhost on the desktop machine.'
      });
      return;
    }
    next();
  };

  if (config.allowLocalCompanionUi) {
    app.get('/', loopbackOnly, (_req, res) => {
      res.type('html').send(COMPANION_HTML);
    });

    app.get('/api/status', loopbackOnly, async (_req, res) => {
      const snapshot = await getStatusSnapshot();
      const qrDataUrl = await pairingManager.generateQrDataUrl({
        host: snapshot.primaryIp,
        hosts: snapshot.localIps,
        port: snapshot.port,
        serverName: snapshot.serverName
      });
      res.json({
        ...snapshot,
        pairingPin: pairingManager.pin,
        qrDataUrl
      });
    });

    app.post('/api/pairing/rotate', loopbackOnly, (_req, res) => {
      const rotated = pairingManager.rotateCredentials();
      gateway?.disconnectAll('Pairing credentials rotated by host');
      res.json({ ok: true, ...rotated });
    });

    app.post('/api/clients/:clientId/disconnect', loopbackOnly, (req, res) => {
      const disconnected = gateway?.disconnectClient(req.params.clientId) || false;
      res.status(disconnected ? 200 : 404).json({ ok: disconnected });
    });

    app.post('/api/browser/refresh', loopbackOnly, async (_req, res) => {
      const browserSnapshot = await browserManager.refreshState();
      res.json({ ok: true, ...browserSnapshot });
    });

    app.post('/api/browser/launch', loopbackOnly, (req, res) => {
      try {
        const browserId = req.body?.browserId === 'edge' ? 'edge' : 'chrome';
        const launched = browserManager.launchDedicatedBrowser(browserId);
        res.json({ ok: true, ...launched });
      } catch (err) {
        res.status(400).json({ ok: false, code: err.code, error: err.message });
      }
    });

    app.post('/api/browser/select-tab', loopbackOnly, async (req, res) => {
      try {
        const result = await browserManager.selectYouTubeTab(req.body?.tabId);
        res.json({ ok: true, ...result });
      } catch (err) {
        res.status(400).json({ ok: false, code: err.code, error: err.message });
      }
    });
  } else {
    app.get('/', loopbackOnly, (_req, res) => {
      res.status(200).json({
        status: 'running',
        mode: 'headless',
        serverName: config.serverName,
        protocolVersion: PROTOCOL_VERSION
      });
    });
  }

  const httpServer = http.createServer(app);

  let statusMonitor = null;

  gateway = new WebSocketGateway({
    httpServer,
    serverName: config.serverName,
    pairingManager,
    commandHandler,
    authTimeoutMs: config.authTimeoutMs,
    heartbeatIntervalMs: config.heartbeatIntervalMs,
    onClientsChanged: (devices) => {
      if (devices.length > 0 && statusMonitor) {
        statusMonitor.lastSignature = null;
        void statusMonitor.pollOnce();
      }
    }
  });

  statusMonitor = new StatusMonitor({
    gateway,
    browserManager,
    youtubeController: browserManager.youtubeController,
    pollIntervalMs: config.statusPollIntervalMs
  });
  statusMonitor.start();

  await new Promise((resolve, reject) => {
    httpServer.once('error', reject);
    httpServer.listen(config.port, config.host, () => {
      httpServer.off('error', reject);
      const addr = httpServer.address();
      actualPort = typeof addr === 'object' && addr ? addr.port : config.port;
      resolve();
    });
  });

  const discoveryResponder = new LanDiscoveryResponder({
    port: configOverrides.discoveryPort === false ? false : config.discoveryPort,
    host: config.host,
    getAnnouncementPayload: () => {
      const { primaryIp, localIps } = getNetworkInfo();
      return {
        serverName: config.serverName,
        host: primaryIp,
        hosts: localIps,
        port: actualPort,
        protocolVersion: PROTOCOL_VERSION
      };
    }
  });
  await discoveryResponder.start();

  const getPairingDetails = async () => {
    const { primaryIp, localIps } = getNetworkInfo();
    const info = {
      host: primaryIp,
      hosts: localIps,
      port: actualPort,
      serverName: config.serverName
    };
    return {
      ...info,
      discoveryPort: discoveryResponder.actualPort,
      pin: pairingManager.pin,
      token: pairingManager.token,
      payload: pairingManager.buildPairingPayload(info),
      qrTerminal: await pairingManager.generateQrTerminal(info)
    };
  };

  const stop = async () => {
    statusMonitor.stop();
    await discoveryResponder.stop();
    await browserManager.closeAllTabSessions();
    await gateway.close();
    httpServer.closeAllConnections?.();
    await new Promise((resolve) => httpServer.close(() => resolve()));
  };

  return {
    config: { ...config, port: actualPort, discoveryPort: discoveryResponder.actualPort },
    httpServer,
    gateway,
    pairingManager,
    browserManager,
    statusMonitor,
    discoveryResponder,
    commandHandler,
    getStatusSnapshot,
    getPairingDetails,
    stop
  };
}

async function main() {
  const server = await createDesktopServer();
  const details = await server.getPairingDetails();

  const initialSnapshot = await server.getStatusSnapshot();

  console.log('\n================================================');
  console.log(' YouTube Remote - Desktop WebSocket Server');
  console.log('================================================');
  console.log(` Computer Name : ${details.serverName}`);
  console.log(` Primary IPv4  : ${details.host}`);
  console.log(` All Local IPs : ${details.hosts.join(', ') || '127.0.0.1'}`);
  console.log(` WebSocket URL : ws://${details.host}:${details.port}`);
  console.log(` LAN Discovery : UDP port ${details.discoveryPort}`);
  console.log(` Pairing PIN   : ${details.pin}`);
  console.log(` CDP Port      : 127.0.0.1:${server.config.cdpPort}`);
  console.log(
    ` Browsers Found: ${initialSnapshot.availableBrowsers.map((b) => b.name).join(', ') || 'None'}`
  );
  console.log(
    ` Browser Status: ${initialSnapshot.browserConnected ? initialSnapshot.browserInfo?.browser : 'Not attached'}`
  );
  console.log(` YouTube Tabs  : ${initialSnapshot.youtubeTabs.length}`);
  if (server.config.allowLocalCompanionUi) {
    console.log(` Local UI      : http://127.0.0.1:${details.port}`);
  } else {
    console.log(' Mode          : Headless');
  }
  console.log('------------------------------------------------');
  if (initialSnapshot.guidance) {
    console.log(` Note: ${initialSnapshot.guidance}`);
    console.log('------------------------------------------------');
  }
  console.log(' Scan this QR code from YouTube Remote Android:\n');
  console.log(details.qrTerminal);
  console.log('Press Ctrl+C to stop the server.\n');

  const shutdown = async (signal) => {
    console.log(`\nReceived ${signal}, shutting down cleanly...`);
    await server.stop();
    process.exit(0);
  };

  process.on('SIGINT', () => void shutdown('SIGINT'));
  process.on('SIGTERM', () => void shutdown('SIGTERM'));
}

const isMainEntry =
  process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href;

if (isMainEntry) {
  main().catch((err) => {
    console.error('Failed to start YouTube Remote desktop server:', err);
    process.exit(1);
  });
}
