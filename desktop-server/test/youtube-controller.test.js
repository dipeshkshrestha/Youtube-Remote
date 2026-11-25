import assert from 'node:assert/strict';
import http from 'node:http';
import test from 'node:test';
import WebSocket, { WebSocketServer } from 'ws';
import { createDesktopServer } from '../src/server.js';

/**
 * Simulates a stateful Chrome/YouTube DOM tab behind a real HTTP + WebSocket CDP endpoint.
 * Executes the generated Runtime.evaluate scripts against a lightweight DOM/HTML5 video mock
 * so we verify the actual JS scripts emitted by YouTubeController!
 */
function createStatefulYouTubeCdpMock() {
  let port = 0;
  let currentUrl = 'https://www.youtube.com/watch?v=dQw4w9WgXcQ';
  let tabTitle = 'Rick Astley - Never Gonna Give You Up - YouTube';

  const state = {
    paused: true,
    ended: false,
    readyState: 4,
    currentTime: 25,
    duration: 212,
    volume: 0.8,
    muted: false,
    playbackRate: 1.0,
    isFullscreen: false,
    isTheater: false,
    subtitlesEnabled: false,
    adPlaying: false,
    title: 'Never Gonna Give You Up',
    channelName: 'Rick Astley',
    navigatedUrls: [],
    dispatchedKeys: []
  };

  function runYouTubeDomScript(expression) {
    const makeVideo = () => ({
      get paused() {
        return state.paused;
      },
      get ended() {
        return state.ended;
      },
      get readyState() {
        return state.readyState;
      },
      get currentTime() {
        return state.currentTime;
      },
      set currentTime(v) {
        state.currentTime = Number(v);
      },
      get duration() {
        return state.duration;
      },
      get volume() {
        return state.volume;
      },
      set volume(v) {
        state.volume = Number(v);
      },
      get muted() {
        return state.muted;
      },
      set muted(v) {
        state.muted = Boolean(v);
      },
      get playbackRate() {
        return state.playbackRate;
      },
      set playbackRate(v) {
        state.playbackRate = Number(v);
      },
      textTracks: [{ mode: state.subtitlesEnabled ? 'showing' : 'disabled' }],
      async play() {
        state.paused = false;
        state.ended = false;
      },
      pause() {
        state.paused = true;
      },
      async requestFullscreen() {
        state.isFullscreen = true;
      }
    });

    const videoObj = makeVideo();

    const makeButton = (kind) => ({
      getAttribute(attr) {
        if (kind === 'subtitles' && attr === 'aria-pressed') {
          return state.subtitlesEnabled ? 'true' : 'false';
        }
        if (kind === 'subtitles' && attr === 'aria-disabled') {
          return 'false';
        }
        if (kind === 'next' && attr === 'href') {
          return '/watch?v=nextVideo123';
        }
        if (kind === 'prev' && attr === 'href') {
          return '/watch?v=prevVideo123';
        }
        return null;
      },
      getBoundingClientRect: () => ({ width: 40, height: 40 }),
      click() {
        if (kind === 'fullscreen') state.isFullscreen = !state.isFullscreen;
        if (kind === 'theater') state.isTheater = !state.isTheater;
        if (kind === 'subtitles') state.subtitlesEnabled = !state.subtitlesEnabled;
        if (kind === 'next') {
          currentUrl = 'https://www.youtube.com/watch?v=nextVideo123';
          state.title = 'Next Autoplay Video';
          state.currentTime = 0;
        }
        if (kind === 'prev') {
          currentUrl = 'https://www.youtube.com/watch?v=prevVideo123';
          state.title = 'Previous Video';
          state.currentTime = 0;
        }
      }
    });

    const playerObj = {
      classList: {
        contains(cls) {
          if (cls === 'ytp-fullscreen') return state.isFullscreen;
          if (cls === 'ad-showing') return state.adPlaying;
          return false;
        }
      },
      async requestFullscreen() {
        state.isFullscreen = true;
      }
    };

    const documentMock = {
      title: tabTitle,
      get fullscreenElement() {
        return state.isFullscreen ? playerObj : null;
      },
      async exitFullscreen() {
        state.isFullscreen = false;
      },
      querySelector(selector) {
        if (selector.includes('video')) return videoObj;
        if (selector === '#movie_player' || selector === '.html5-video-player') return playerObj;
        if (selector.includes('ytd-watch-metadata') || selector.includes('#title h1')) {
          return { textContent: state.title };
        }
        if (selector.includes('channel-name')) {
          return { textContent: state.channelName };
        }
        if (selector === '.ytp-subtitles-button') return makeButton('subtitles');
        if (selector === '.ytp-fullscreen-button') return makeButton('fullscreen');
        if (selector === '.ytp-size-button') return makeButton('theater');
        if (selector === '.ytp-next-button') return makeButton('next');
        if (selector === '.ytp-prev-button') return makeButton('prev');
        if (selector === 'ytd-watch-flexy') {
          return { hasAttribute: (a) => a === 'theater' && state.isTheater };
        }
        return null;
      },
      querySelectorAll(selector) {
        if (selector.includes('ytd-video-renderer')) {
          return [
            {
              querySelector(sub) {
                if (sub.includes('a#video-title')) {
                  return { getAttribute: () => '/watch?v=searchVid01', textContent: 'Search Result One' };
                }
                if (sub.includes('#video-title')) return { textContent: 'Search Result One' };
                if (sub.includes('channel-name')) return { textContent: 'Demo Channel' };
                if (sub.includes('time-status')) return { textContent: '4:15' };
                return null;
              }
            }
          ];
        }
        if (selector.includes('ytd-macro-markers-list-item-renderer')) {
          return [
            {
              querySelector(sub) {
                if (sub.includes('h4')) return { textContent: 'Intro & Hook' };
                if (sub.includes('#time')) return { textContent: '0:00' };
                return null;
              }
            },
            {
              querySelector(sub) {
                if (sub.includes('h4')) return { textContent: 'Main Solo' };
                if (sub.includes('#time')) return { textContent: '1:25' };
                return null;
              }
            }
          ];
        }
        if (selector.includes('ytd-playlist-panel-video-renderer')) {
          return [
            {
              querySelector(sub) {
                if (sub.includes('href')) {
                  return { getAttribute: () => '/watch?v=queueVid99' };
                }
                if (sub.includes('#video-title')) return { textContent: 'Up Next Hit Song' };
                if (sub.includes('#channel-name')) return { textContent: 'Synth Channel' };
                if (sub.includes('time-status')) return { textContent: '3:42' };
                return null;
              }
            }
          ];
        }
        return [];
      }
    };

    const windowMock = {
      location: {
        get href() {
          return currentUrl;
        }
      },
      history: { length: 2, back() {} },
      getComputedStyle: () => ({ display: 'block', visibility: 'visible' })
    };

    const fn = new Function('document', 'window', `return (${expression});`);
    return fn(documentMock, windowMock);
  }

  const wss = new WebSocketServer({ noServer: true });
  wss.on('connection', (ws) => {
    ws.on('message', async (raw) => {
      const msg = JSON.parse(raw.toString('utf8'));
      if (msg.method === 'Page.enable') {
        ws.send(JSON.stringify({ id: msg.id, result: {} }));
        return;
      }
      if (msg.method === 'Page.navigate') {
        currentUrl = msg.params.url;
        state.navigatedUrls.push(currentUrl);
        ws.send(JSON.stringify({ id: msg.id, result: { frameId: 'main' } }));
        return;
      }
      if (msg.method === 'Input.dispatchKeyEvent') {
        state.dispatchedKeys.push(msg.params.key);
        ws.send(JSON.stringify({ id: msg.id, result: {} }));
        return;
      }
      if (msg.method === 'Runtime.evaluate') {
        try {
          const val = await runYouTubeDomScript(msg.params.expression);
          ws.send(
            JSON.stringify({
              id: msg.id,
              result: { result: { type: typeof val, value: val } }
            })
          );
        } catch (err) {
          ws.send(
            JSON.stringify({
              id: msg.id,
              result: { exceptionDetails: { text: err.message } }
            })
          );
        }
      }
    });
  });

  const httpServer = http.createServer((req, res) => {
    if (req.url === '/json/version') {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ Browser: 'Chrome/132.0.0.0', 'Protocol-Version': '1.3' }));
      return;
    }
    if (req.url === '/json/list') {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(
        JSON.stringify([
          {
            id: 'yt-tab-1',
            type: 'page',
            title: tabTitle,
            url: currentUrl,
            webSocketDebuggerUrl: `ws://127.0.0.1:${port}/devtools/page/yt-tab-1`
          }
        ])
      );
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
    state,
    async start() {
      await new Promise((resolve) => {
        httpServer.listen(0, '127.0.0.1', () => {
          port = httpServer.address().port;
          resolve();
        });
      });
      return port;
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

function connectAndAuth(wsUrl, token) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(wsUrl);
    const responses = [];
    const events = [];
    const responseWaiters = [];
    const eventWaiters = [];

    ws.on('message', (raw) => {
      const msg = JSON.parse(raw.toString('utf8'));
      if (msg.type === 'event') {
        if (eventWaiters.length > 0) eventWaiters.shift()(msg);
        else events.push(msg);
      } else {
        if (responseWaiters.length > 0) responseWaiters.shift()(msg);
        else responses.push(msg);
      }
    });

    ws.nextResponse = (timeoutMs = 3000) => {
      if (responses.length > 0) return Promise.resolve(responses.shift());
      return new Promise((res, rej) => {
        const t = setTimeout(() => rej(new Error('Timeout waiting for response')), timeoutMs);
        responseWaiters.push((m) => {
          clearTimeout(t);
          res(m);
        });
      });
    };

    ws.nextEvent = (timeoutMs = 3000) => {
      if (events.length > 0) return Promise.resolve(events.shift());
      return new Promise((res, rej) => {
        const t = setTimeout(() => rej(new Error('Timeout waiting for event')), timeoutMs);
        eventWaiters.push((m) => {
          clearTimeout(t);
          res(m);
        });
      });
    };

    ws.sendCommand = async (action, params = {}) => {
      const requestId = `req-${Math.random().toString(36).slice(2, 8)}`;
      ws.send(JSON.stringify({ type: 'command', requestId, action, params }));
      const res = await ws.nextResponse();
      assert.equal(res.requestId, requestId);
      return res;
    };

    ws.once('open', async () => {
      try {
        await ws.nextResponse(); // hello
        ws.send(JSON.stringify({ type: 'auth', token, deviceName: 'Phase3 Phone' }));
        const auth = await ws.nextResponse();
        assert.equal(auth.success, true);
        resolve(ws);
      } catch (err) {
        reject(err);
      }
    });
    ws.once('error', reject);
  });
}

test('YouTubeController executes all playback controls and StatusMonitor syncs desktop changes', async (t) => {
  const mockCdp = createStatefulYouTubeCdpMock();
  const cdpPort = await mockCdp.start();

  const server = await createDesktopServer({
    port: 0,
    discoveryPort: 0,
    host: '127.0.0.1',
    cdpPort,
    statusPollIntervalMs: 120
  });

  const details = await server.getPairingDetails();
  const ws = await connectAndAuth(`ws://127.0.0.1:${details.port}`, details.token);

  t.after(async () => {
    ws.terminate();
    await server.stop();
    await mockCdp.stop();
  });

  // Initial player_status event pushed automatically on authentication
  const initialEvent = await ws.nextEvent();
  assert.equal(initialEvent.event, 'player_status');
  assert.equal(initialEvent.data.player.videoId, 'dQw4w9WgXcQ');
  assert.equal(initialEvent.data.player.paused, true);

  // Play & Pause
  let res = await ws.sendCommand('play');
  assert.equal(res.success, true);
  assert.equal(res.result.playing, true);

  res = await ws.sendCommand('play_pause');
  assert.equal(res.success, true);
  assert.equal(res.result.paused, true);

  // Seek forward, backward, seek_to
  res = await ws.sendCommand('seek_forward', { seconds: 15 });
  assert.equal(res.result.currentTime, 40);

  res = await ws.sendCommand('seek_backward', { seconds: 10 });
  assert.equal(res.result.currentTime, 30);

  res = await ws.sendCommand('seek_to', { seconds: 90 });
  assert.equal(res.result.currentTime, 90);

  // Volume & Mute
  res = await ws.sendCommand('set_volume', { volume: 45 });
  assert.equal(res.result.volume, 45);
  assert.equal(res.result.muted, false);

  res = await ws.sendCommand('volume_up');
  assert.equal(res.result.volume, 55);

  res = await ws.sendCommand('volume_down');
  assert.equal(res.result.volume, 45);

  res = await ws.sendCommand('mute');
  assert.equal(res.result.muted, true);

  res = await ws.sendCommand('unmute');
  assert.equal(res.result.muted, false);

  // Speed, Fullscreen, Theater, Subtitles
  res = await ws.sendCommand('set_playback_speed', { speed: 1.5 });
  assert.equal(res.result.playbackSpeed, 1.5);

  res = await ws.sendCommand('fullscreen');
  assert.equal(res.result.isFullscreen, true);

  res = await ws.sendCommand('toggle_theater_mode');
  assert.equal(res.result.isTheaterMode, true);

  res = await ws.sendCommand('toggle_subtitles');
  assert.equal(res.result.subtitlesEnabled, true);

  // Next & Previous
  res = await ws.sendCommand('next_video');
  assert.equal(res.result.videoId, 'nextVideo123');

  res = await ws.sendCommand('previous_video');
  assert.equal(res.result.videoId, 'prevVideo123');

  // Search & Select Video
  res = await ws.sendCommand('search_youtube', { query: 'lofi beats' });
  assert.equal(res.success, true);
  assert.equal(res.result.results.length, 1);
  assert.equal(res.result.results[0].videoId, 'searchVid01');

  res = await ws.sendCommand('select_video', { videoId: 'searchVid01' });
  assert.equal(res.success, true);
  assert.equal(res.result.videoId, 'searchVid01');

  // Chapters & Up Next Queue
  res = await ws.sendCommand('get_chapters_and_queue');
  assert.equal(res.success, true);
  assert.equal(res.result.chapters.length, 2);
  assert.equal(res.result.chapters[0].title, 'Intro & Hook');
  assert.equal(res.result.chapters[1].timeSeconds, 85);
  assert.equal(res.result.queue.length, 1);
  assert.equal(res.result.queue[0].videoId, 'queueVid99');

  // Simulate manual desktop keyboard/mouse change -> StatusMonitor broadcasts update
  mockCdp.state.paused = false;
  mockCdp.state.volume = 0.2;
  const deadline = Date.now() + 2500;
  let synced = null;
  while (Date.now() < deadline) {
    const evt = await ws.nextEvent(2500);
    if (
      evt.event === 'player_status' &&
      evt.data.player?.volume === 20 &&
      evt.data.player?.playing === true
    ) {
      synced = evt;
      break;
    }
  }
  assert.ok(synced, 'Expected StatusMonitor to broadcast updated volume=20 and playing=true');
});
