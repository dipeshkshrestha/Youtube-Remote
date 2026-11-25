import assert from 'node:assert/strict';
import http from 'node:http';
import test from 'node:test';
import WebSocket, { WebSocketServer } from 'ws';
import {
  detectInstalledBrowsers,
  getDedicatedProfileDir
} from '../src/browser-detector.js';
import { BrowserManager, parseYouTubeTabInfo } from '../src/browser-manager.js';
import { createDesktopServer } from '../src/server.js';

function createMockCdpServer(initialTabs) {
  let tabs = [...initialTabs];
  let activatedTabIds = [];
  let port = 0;

  const wss = new WebSocketServer({ noServer: true });
  wss.on('connection', (ws) => {
    ws.on('message', (raw) => {
      const msg = JSON.parse(raw.toString('utf8'));
      if (msg.method === 'Runtime.evaluate') {
        ws.send(
          JSON.stringify({
            id: msg.id,
            result: {
              result: {
                type: 'string',
                value: 'evaluated-ok'
              }
            }
          })
        );
      }
    });
  });

  const httpServer = http.createServer((req, res) => {
    if (req.url === '/json/version') {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(
        JSON.stringify({
          Browser: 'Chrome/132.0.6834.83',
          'Protocol-Version': '1.3',
          'User-Agent': 'Mozilla/5.0 Test'
        })
      );
      return;
    }

    if (req.url === '/json/list') {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(
        JSON.stringify(
          tabs.map((tab) => ({
            ...tab,
            webSocketDebuggerUrl: `ws://127.0.0.1:${port}/devtools/page/${tab.id}`
          }))
        )
      );
      return;
    }

    if (req.url?.startsWith('/json/activate/')) {
      const targetId = decodeURIComponent(req.url.slice('/json/activate/'.length));
      activatedTabIds.push(targetId);
      res.writeHead(200, { 'Content-Type': 'text/plain' });
      res.end('Target activated');
      return;
    }

    res.writeHead(404);
    res.end();
  });

  httpServer.on('upgrade', (req, socket, head) => {
    wss.handleUpgrade(req, socket, head, (ws) => {
      wss.emit('connection', ws, req);
    });
  });

  return {
    async start() {
      await new Promise((resolve) => {
        httpServer.listen(0, '127.0.0.1', () => {
          port = httpServer.address().port;
          resolve();
        });
      });
      return port;
    },
    setTabs(nextTabs) {
      tabs = [...nextTabs];
    },
    getActivatedTabIds() {
      return activatedTabIds;
    },
    async stop() {
      for (const client of wss.clients) {
        client.terminate();
      }
      await new Promise((resolve) => wss.close(() => resolve()));
      httpServer.closeAllConnections?.();
      await new Promise((resolve) => httpServer.close(() => resolve()));
    }
  };
}

function openAuthenticatedClient(wsUrl, token) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(wsUrl);
    const messages = [];
    const waiters = [];

    ws.on('message', (raw) => {
      const msg = JSON.parse(raw.toString('utf8'));
      if (msg.type === 'event') {
        return;
      }
      if (waiters.length > 0) {
        waiters.shift()(msg);
      } else {
        messages.push(msg);
      }
    });

    ws.nextMessage = (timeoutMs = 3000) => {
      if (messages.length > 0) return Promise.resolve(messages.shift());
      return new Promise((res, rej) => {
        const timer = setTimeout(() => rej(new Error('Timeout waiting for WS message')), timeoutMs);
        waiters.push((m) => {
          clearTimeout(timer);
          res(m);
        });
      });
    };

    ws.once('open', async () => {
      try {
        await ws.nextMessage(); // hello
        ws.send(JSON.stringify({ type: 'auth', token, deviceName: 'Phase2 Test Phone' }));
        const auth = await ws.nextMessage();
        assert.equal(auth.success, true);
        resolve(ws);
      } catch (err) {
        reject(err);
      }
    });
    ws.once('error', reject);
  });
}

test('detectInstalledBrowsers finds Windows Chrome and Edge and isolated profile paths', () => {
  const existing = new Set([
    'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
    'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe'
  ]);

  const detected = detectInstalledBrowsers({
    platform: 'win32',
    env: {
      PROGRAMFILES: 'C:\\Program Files',
      'PROGRAMFILES(X86)': 'C:\\Program Files (x86)',
      LOCALAPPDATA: 'C:\\Users\\Demo\\AppData\\Local'
    },
    existsSync: (p) => existing.has(p)
  });

  assert.equal(detected.length, 2);
  assert.equal(detected[0].id, 'edge');
  assert.equal(detected[1].id, 'chrome');

  const profileDir = getDedicatedProfileDir('chrome', {
    platform: 'win32',
    env: { LOCALAPPDATA: 'C:\\Users\\Demo\\AppData\\Local' }
  });
  assert.equal(
    profileDir,
    'C:\\Users\\Demo\\AppData\\Local\\YouTubeRemote\\Profiles\\chrome'
  );
});

test('parseYouTubeTabInfo classifies YouTube URLs and rejects non-YouTube URLs', () => {
  const watch = parseYouTubeTabInfo('https://www.youtube.com/watch?v=dQw4w9WgXcQ');
  assert.deepEqual(watch, {
    host: 'www.youtube.com',
    pageType: 'watch',
    videoId: 'dQw4w9WgXcQ'
  });

  const shorts = parseYouTubeTabInfo('https://youtube.com/shorts/abc123XYZ');
  assert.deepEqual(shorts, {
    host: 'youtube.com',
    pageType: 'shorts',
    videoId: 'abc123XYZ'
  });

  const shortLink = parseYouTubeTabInfo('https://youtu.be/xyz987');
  assert.deepEqual(shortLink, {
    host: 'youtu.be',
    pageType: 'watch',
    videoId: 'xyz987'
  });

  assert.equal(parseYouTubeTabInfo('https://www.google.com/search?q=youtube'), null);
  assert.equal(parseYouTubeTabInfo('chrome://settings'), null);
});

test('BrowserManager discovers YouTube tabs via CDP and supports list/select commands over WebSocket', async (t) => {
  const mockCdp = createMockCdpServer([
    {
      id: 'tab-gmail',
      type: 'page',
      title: 'Inbox',
      url: 'https://mail.google.com/'
    },
    {
      id: 'tab-yt-home',
      type: 'page',
      title: 'YouTube',
      url: 'https://www.youtube.com/'
    },
    {
      id: 'tab-yt-watch',
      type: 'page',
      title: 'Lofi Hip Hop Radio - YouTube',
      url: 'https://www.youtube.com/watch?v=jfKfPfyJRdk'
    }
  ]);

  const cdpPort = await mockCdp.start();
  t.after(async () => {
    await mockCdp.stop();
  });

  const server = await createDesktopServer({
    port: 0,
    host: '127.0.0.1',
    cdpPort
  });
  t.after(async () => {
    await server.stop();
  });

  const details = await server.getPairingDetails();
  const ws = await openAuthenticatedClient(`ws://127.0.0.1:${details.port}`, details.token);
  t.after(() => ws.close());

  // List YouTube tabs -> filters out Gmail, auto-selects watch tab
  ws.send(
    JSON.stringify({
      type: 'command',
      requestId: 'cmd-tabs-1',
      action: 'list_youtube_tabs'
    })
  );
  const listRes = await ws.nextMessage();
  assert.equal(listRes.success, true);
  assert.equal(listRes.result.browserConnected, true);
  assert.equal(listRes.result.browserInfo.browser, 'Chrome/132.0.6834.83');
  assert.equal(listRes.result.tabs.length, 2);
  assert.equal(listRes.result.activeTabId, 'tab-yt-watch');
  assert.equal(listRes.result.activeTab.videoId, 'jfKfPfyJRdk');

  // Switch active tab to tab-yt-home
  ws.send(
    JSON.stringify({
      type: 'command',
      requestId: 'cmd-select-1',
      action: 'select_youtube_tab',
      params: { tabId: 'tab-yt-home' }
    })
  );
  const selectRes = await ws.nextMessage();
  assert.equal(selectRes.success, true);
  assert.equal(selectRes.result.selectedTab.tabId, 'tab-yt-home');
  assert.deepEqual(mockCdp.getActivatedTabIds(), ['tab-yt-home']);

  // Verify CdpTabSession attaches & evaluates script on active tab
  const { session } = await server.browserManager.getActiveTabSession();
  const evalVal = await session.evaluate('1 + 1');
  assert.equal(evalVal, 'evaluated-ok');

  // When all YouTube tabs close, browserConnected stays true but status indicates no_youtube_tab
  mockCdp.setTabs([
    { id: 'tab-docs', type: 'page', title: 'Docs', url: 'https://docs.google.com/' }
  ]);
  ws.send(
    JSON.stringify({
      type: 'command',
      requestId: 'cmd-tabs-empty',
      action: 'list_youtube_tabs'
    })
  );
  const emptyRes = await ws.nextMessage();
  assert.equal(emptyRes.success, true);
  assert.equal(emptyRes.result.browserConnected, true);
  assert.equal(emptyRes.result.cdpStatus, 'no_youtube_tab');
  assert.equal(emptyRes.result.tabs.length, 0);
});

test('launchDedicatedBrowser spawns isolated user-data-dir without shell', () => {
  const spawnCalls = [];
  const mkdirCalls = [];

  const manager = new BrowserManager({
    cdpPort: 9222,
    detectBrowsers: () => [
      {
        id: 'chrome',
        name: 'Google Chrome',
        executablePath: 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe'
      }
    ],
    fsModule: {
      mkdirSync: (dir, opts) => mkdirCalls.push({ dir, opts })
    },
    spawnProcess: (exe, args, opts) => {
      spawnCalls.push({ exe, args, opts });
      return { unref() {} };
    }
  });

  const launchResult = manager.launchDedicatedBrowser('chrome');
  assert.equal(launchResult.launched, true);
  assert.equal(launchResult.browserId, 'chrome');
  assert.equal(mkdirCalls.length, 1);
  assert.equal(spawnCalls.length, 1);
  assert.equal(spawnCalls[0].opts.shell, false);
  assert.ok(spawnCalls[0].args.includes('--remote-debugging-port=9222'));
  assert.ok(spawnCalls[0].args.includes('--remote-debugging-address=127.0.0.1'));
  assert.ok(spawnCalls[0].args.some((a) => a.startsWith('--user-data-dir=')));
});
