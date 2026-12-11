const PROTOCOL_VERSION = '1.0.0';
const KEEPALIVE_ALARM = 'ytRemoteKeepalive';
const ALLOWED_YOUTUBE_HOSTS = new Set([
  'www.youtube.com',
  'youtube.com',
  'm.youtube.com',
  'music.youtube.com',
  'youtu.be'
]);

const YOUTUBE_URL_PATTERNS = [
  'https://www.youtube.com/*',
  'https://youtube.com/*',
  'https://m.youtube.com/*',
  'https://music.youtube.com/*'
];

let ws = null;
let connectionStatus = 'disconnected'; // disconnected | connecting | connected | error
let lastError = null;
let controlledTabId = null;
let pendingPin = null;
let manualDisconnect = false;
let reconnectTimer = null;
let keepAliveTimer = null;
let statusPollTimer = null;
let lastStatusSignature = null;
const pendingPhonePings = new Map();

function getBrowserLabel() {
  const ua = (self.navigator?.userAgent || '').toLowerCase();
  if (ua.includes('edg/')) return 'Microsoft Edge';
  return 'Google Chrome';
}

function classifyYouTubeTab(tab, activeId) {
  let pageType = 'other';
  let videoId = null;
  try {
    const parsed = new URL(tab.url || '');
    if (parsed.pathname === '/watch') {
      pageType = 'watch';
      videoId = parsed.searchParams.get('v');
    } else if (parsed.pathname.startsWith('/shorts/')) {
      pageType = 'shorts';
      videoId = parsed.pathname.split('/')[2] || null;
    } else if (parsed.pathname === '/results') {
      pageType = 'search';
    } else {
      pageType = 'home';
    }
  } catch {}
  return {
    tabId: String(tab.id),
    title: (tab.title || 'YouTube').replace(/\s*-\s*YouTube$/i, '').trim() || 'YouTube',
    url: tab.url || '',
    pageType,
    videoId: videoId && /^[a-zA-Z0-9_-]{6,20}$/.test(videoId) ? videoId : null,
    active: String(tab.id) === String(activeId)
  };
}

async function listYouTubeTabs() {
  const rawTabs = await chrome.tabs.query({ url: YOUTUBE_URL_PATTERNS });
  const tabsList = rawTabs.filter((t) => t.id != null);

  let selectedId = controlledTabId;
  const stillExists = selectedId && tabsList.some((t) => String(t.id) === String(selectedId));
  if (!stillExists) {
    const activeWatch = tabsList.find((t) => t.active && (t.url || '').includes('/watch'));
    const anyWatch = tabsList.find((t) => (t.url || '').includes('/watch'));
    const activeYt = tabsList.find((t) => t.active);
    const chosen = activeWatch || anyWatch || activeYt || tabsList[0] || null;
    selectedId = chosen ? String(chosen.id) : null;
    controlledTabId = selectedId;
  }

  return {
    activeTabId: selectedId,
    tabs: tabsList.map((t) => classifyYouTubeTab(t, selectedId))
  };
}

async function ensureActiveYouTubeTab({ createIfMissing = false, initialUrl = 'https://www.youtube.com' } = {}) {
  const { activeTabId } = await listYouTubeTabs();
  if (activeTabId) {
    return Number(activeTabId);
  }
  if (!createIfMissing) {
    const err = new Error('Open any YouTube tab in your browser to control playback.');
    err.code = 'NO_YOUTUBE_TAB';
    throw err;
  }
  const created = await chrome.tabs.create({ url: initialUrl, active: true });
  controlledTabId = String(created.id);
  return created.id;
}

// Page-context DOM helpers injected into YouTube tabs via chrome.scripting.executeScript (world: MAIN)
function pageExecutePlayerScript(action, params) {
  const findVideo = () =>
    document.querySelector('#movie_player video.html5-main-video') ||
    document.querySelector('video.html5-main-video') ||
    document.querySelector('#movie_player video') ||
    document.querySelector('video');

  const findPlayerRoot = () =>
    document.querySelector('#movie_player') ||
    document.querySelector('.html5-video-player');

  const isVisible = (el) => {
    if (!el) return false;
    const style = window.getComputedStyle(el);
    if (style.display === 'none' || style.visibility === 'hidden') return false;
    const rect = el.getBoundingClientRect();
    return rect.width > 0 && rect.height > 0;
  };

  const extractVideoId = () => {
    try {
      const u = new URL(window.location.href);
      if (u.hostname === 'youtu.be') return u.pathname.split('/').filter(Boolean)[0] || null;
      if (u.pathname === '/watch') return u.searchParams.get('v');
      if (u.pathname.startsWith('/shorts/')) return u.pathname.split('/')[2] || null;
    } catch {}
    return null;
  };

  const readStatus = () => {
    const video = findVideo();
    const player = findPlayerRoot();
    const videoId = extractVideoId();
    const safeId = videoId && /^[a-zA-Z0-9_-]{6,20}$/.test(videoId) ? videoId : null;

    const titleEl =
      document.querySelector('h1.ytd-watch-metadata yt-formatted-string') ||
      document.querySelector('#title h1 yt-formatted-string') ||
      document.querySelector('.ytp-title-link');
    const rawTitle = (titleEl?.textContent || document.title || '').trim();
    const title = rawTitle.replace(/\s*-\s*YouTube$/i, '').trim() || 'YouTube';

    const channelEl =
      document.querySelector('#owner ytd-channel-name a') ||
      document.querySelector('#upload-info ytd-channel-name a') ||
      document.querySelector('ytd-video-owner-renderer #channel-name a');
    const channelName = (channelEl?.textContent || '').trim() || null;

    const subBtn = document.querySelector('.ytp-subtitles-button');
    let subtitlesEnabled = false;
    if (subBtn) {
      subtitlesEnabled = subBtn.getAttribute('aria-pressed') === 'true';
    } else if (video?.textTracks) {
      for (let i = 0; i < video.textTracks.length; i++) {
        if (video.textTracks[i].mode === 'showing') {
          subtitlesEnabled = true;
          break;
        }
      }
    }

    const flexy = document.querySelector('ytd-watch-flexy');
    const isTheaterMode = Boolean(flexy && flexy.hasAttribute('theater'));
    const isFullscreen = Boolean(
      document.fullscreenElement ||
        document.webkitFullscreenElement ||
        player?.classList?.contains('ytp-fullscreen')
    );
    const adPlaying = Boolean(
      player &&
        (player.classList.contains('ad-showing') ||
          player.classList.contains('ad-interrupting'))
    );

    if (!video) {
      return {
        hasVideo: false,
        playing: false,
        paused: true,
        ended: false,
        buffering: false,
        currentTime: 0,
        duration: 0,
        volume: 100,
        muted: false,
        playbackSpeed: 1,
        isFullscreen,
        isTheaterMode,
        subtitlesEnabled,
        adPlaying,
        title,
        channelName,
        videoId: safeId,
        url: window.location.href,
        thumbnailUrl: safeId ? 'https://i.ytimg.com/vi/' + safeId + '/hqdefault.jpg' : null
      };
    }

    const currentTime = Number.isFinite(video.currentTime) ? video.currentTime : 0;
    const duration = Number.isFinite(video.duration) ? video.duration : 0;

    return {
      hasVideo: true,
      playing: !video.paused && !video.ended,
      paused: Boolean(video.paused),
      ended: Boolean(video.ended),
      buffering: video.readyState < 3 && !video.paused && !video.ended,
      currentTime,
      duration,
      volume: Math.round((Number.isFinite(video.volume) ? video.volume : 1) * 100),
      muted: Boolean(video.muted),
      playbackSpeed: Number.isFinite(video.playbackRate) ? video.playbackRate : 1,
      isFullscreen,
      isTheaterMode,
      subtitlesEnabled,
      adPlaying,
      title,
      channelName,
      videoId: safeId,
      url: window.location.href,
      thumbnailUrl: safeId ? 'https://i.ytimg.com/vi/' + safeId + '/hqdefault.jpg' : null
    };
  };

  return (async () => {
    if (action === 'get_player_status') {
      return { ok: true, status: readStatus() };
    }

    if (action === 'get_chapters_and_queue') {
      const parseTime = (text) => {
        const parts = String(text || '').trim().split(':').map(Number);
        if (parts.length < 2 || parts.length > 3 || parts.some((n) => !Number.isFinite(n) || n < 0)) {
          return null;
        }
        return parts.length === 2
          ? parts[0] * 60 + parts[1]
          : parts[0] * 3600 + parts[1] * 60 + parts[2];
      };

      const chapters = [];
      const seenCh = new Set();
      for (const el of document.querySelectorAll('ytd-macro-markers-list-item-renderer, ytd-chapter-renderer')) {
        if (chapters.length >= 60) break;
        const tEl = el.querySelector('h4, #details h4, #chapter-title, .macro-markers');
        const tmEl = el.querySelector('#time, .time');
        const title = (tEl?.textContent || '').trim();
        const timeText = (tmEl?.textContent || '').trim();
        const timeSeconds = parseTime(timeText);
        if (!title || timeSeconds === null) continue;
        const key = timeSeconds + ':' + title;
        if (seenCh.has(key)) continue;
        seenCh.add(key);
        chapters.push({ title, timeSeconds, timeText });
      }

      const queue = [];
      const seenQ = new Set();
      for (const el of document.querySelectorAll('ytd-playlist-panel-video-renderer, ytd-compact-video-renderer')) {
        if (queue.length >= 20) break;
        const link = el.querySelector('a#wc-endpoint, a#thumbnail, a[href*="/watch?v="]');
        const href = link?.getAttribute('href') || '';
        let videoId = null;
        try {
          videoId = new URL(href, 'https://www.youtube.com').searchParams.get('v');
        } catch {}
        if (!videoId || !/^[a-zA-Z0-9_-]{6,20}$/.test(videoId) || seenQ.has(videoId)) continue;
        seenQ.add(videoId);
        const title = (el.querySelector('#video-title, h3')?.textContent || '').trim() || 'YouTube Video';
        const channelName = (el.querySelector('#channel-name a, #byline, .ytd-channel-name')?.textContent || '').trim() || null;
        const durationText = (el.querySelector('ytd-thumbnail-overlay-time-status-renderer #text, span.ytd-thumbnail-overlay-time-status-renderer')?.textContent || '').trim() || null;
        queue.push({
          videoId,
          title,
          channelName,
          durationText,
          url: 'https://www.youtube.com/watch?v=' + videoId,
          thumbnailUrl: 'https://i.ytimg.com/vi/' + videoId + '/hqdefault.jpg'
        });
      }

      return { ok: true, chapters, queue };
    }

    const video = findVideo();
    const player = findPlayerRoot();
    if (!video && action !== 'next_video' && action !== 'previous_video' && action !== 'toggle_theater_mode') {
      return {
        ok: false,
        code: 'NO_ACTIVE_VIDEO',
        message: 'No YouTube HTML5 video player was found on the active tab.'
      };
    }

    switch (action) {
      case 'play': {
        if (video.paused) {
          try {
            await video.play();
          } catch {
            document.querySelector('.ytp-play-button')?.click();
          }
        }
        return { ok: true, status: readStatus() };
      }
      case 'pause': {
        video.pause();
        return { ok: true, status: readStatus() };
      }
      case 'play_pause': {
        if (video.paused || video.ended) {
          try {
            await video.play();
          } catch {
            document.querySelector('.ytp-play-button')?.click();
          }
        } else {
          video.pause();
        }
        return { ok: true, status: readStatus() };
      }
      case 'seek_forward': {
        const step = typeof params?.seconds === 'number' ? params.seconds : 10;
        const maxDur = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : Infinity;
        video.currentTime = Math.min(maxDur, (video.currentTime || 0) + step);
        return { ok: true, status: readStatus() };
      }
      case 'seek_backward': {
        const step = typeof params?.seconds === 'number' ? params.seconds : 10;
        video.currentTime = Math.max(0, (video.currentTime || 0) - step);
        return { ok: true, status: readStatus() };
      }
      case 'seek_to': {
        const target = typeof params?.seconds === 'number' ? params.seconds : 0;
        const maxDur = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : target;
        video.currentTime = Math.max(0, Math.min(maxDur, target));
        return { ok: true, status: readStatus() };
      }
      case 'volume_up': {
        const step = typeof params?.step === 'number' ? params.step : 10;
        video.muted = false;
        video.volume = Math.min(1, Math.max(0, (video.volume || 0) + step / 100));
        return { ok: true, status: readStatus() };
      }
      case 'volume_down': {
        const step = typeof params?.step === 'number' ? params.step : 10;
        video.volume = Math.max(0, Math.min(1, (video.volume || 0) - step / 100));
        if (video.volume === 0) video.muted = true;
        return { ok: true, status: readStatus() };
      }
      case 'set_volume': {
        const level = Math.max(0, Math.min(100, Number(params?.volume ?? 50)));
        video.volume = level / 100;
        video.muted = level === 0;
        return { ok: true, status: readStatus() };
      }
      case 'mute': {
        video.muted = true;
        return { ok: true, status: readStatus() };
      }
      case 'unmute': {
        video.muted = false;
        if (video.volume === 0) video.volume = 0.5;
        return { ok: true, status: readStatus() };
      }
      case 'set_playback_speed': {
        const spd = Math.max(0.25, Math.min(2.0, Number(params?.speed ?? 1.0)));
        video.playbackRate = spd;
        return { ok: true, status: readStatus() };
      }
      case 'fullscreen': {
        const btn = document.querySelector('.ytp-fullscreen-button');
        if (btn && isVisible(btn)) {
          btn.click();
          return { ok: true, status: readStatus() };
        }
        try {
          if (document.fullscreenElement || document.webkitFullscreenElement) {
            await document.exitFullscreen?.();
          } else if (player?.requestFullscreen) {
            await player.requestFullscreen();
          } else if (video.requestFullscreen) {
            await video.requestFullscreen();
          }
          return { ok: true, status: readStatus() };
        } catch {
          return {
            ok: false,
            code: 'ACTION_NOT_AVAILABLE',
            message: 'Browser blocked fullscreen without a direct tab click.'
          };
        }
      }
      case 'toggle_theater_mode': {
        const btn = document.querySelector('.ytp-size-button');
        if (btn && isVisible(btn)) {
          btn.click();
          return { ok: true, status: readStatus() };
        }
        return {
          ok: false,
          code: 'ACTION_NOT_AVAILABLE',
          message: 'Theater mode button not available on this page.'
        };
      }
      case 'toggle_subtitles': {
        const btn = document.querySelector('.ytp-subtitles-button');
        if (btn && btn.getAttribute('aria-disabled') !== 'true') {
          btn.click();
          return { ok: true, status: readStatus() };
        }
        if (video.textTracks && video.textTracks.length > 0) {
          const anyShowing = Array.from(video.textTracks).some((t) => t.mode === 'showing');
          for (let i = 0; i < video.textTracks.length; i++) {
            video.textTracks[i].mode = anyShowing ? 'disabled' : i === 0 ? 'showing' : 'disabled';
          }
          return { ok: true, status: readStatus() };
        }
        return {
          ok: false,
          code: 'ACTION_NOT_AVAILABLE',
          message: 'Subtitles/CC are unavailable for this video.'
        };
      }
      case 'next_video': {
        const nextBtn = document.querySelector('.ytp-next-button');
        const hasNextHref = Boolean(nextBtn?.getAttribute('href'));
        const isDisabled = nextBtn?.getAttribute('aria-disabled') === 'true';
        if (nextBtn && !isDisabled && (hasNextHref || isVisible(nextBtn))) {
          nextBtn.click();
          return { ok: true, status: readStatus() };
        }
        return {
          ok: false,
          code: 'ACTION_NOT_AVAILABLE',
          message: 'No next video is available in this queue.'
        };
      }
      case 'previous_video': {
        const prevBtn = document.querySelector('.ytp-prev-button');
        const hasPrevHref = Boolean(prevBtn?.getAttribute('href'));
        const isDisabled = prevBtn?.getAttribute('aria-disabled') === 'true';
        if (prevBtn && !isDisabled && hasPrevHref) {
          prevBtn.click();
          return { ok: true, status: readStatus() };
        }
        if (video && (video.currentTime || 0) > 3) {
          video.currentTime = 0;
          return { ok: true, status: readStatus() };
        }
        if (window.history.length > 1) {
          window.history.back();
          return { ok: true, status: readStatus() };
        }
        return {
          ok: false,
          code: 'ACTION_NOT_AVAILABLE',
          message: 'No previous video is available.'
        };
      }
      default:
        return {
          ok: false,
          code: 'UNSUPPORTED_ACTION',
          message: 'Unsupported action: ' + action
        };
    }
  })();
}

function pageScrapeSearchScript() {
  const items = [];
  const seen = new Set();
  const renderers = document.querySelectorAll('ytd-video-renderer, ytm-video-with-context-renderer');
  for (const el of renderers) {
    if (items.length >= 15) break;
    const link = el.querySelector('a#video-title, a#thumbnail, a[href*="/watch?v="]');
    const href = link?.getAttribute('href') || '';
    let videoId = null;
    try {
      videoId = new URL(href, 'https://www.youtube.com').searchParams.get('v');
    } catch {}
    if (!videoId || !/^[a-zA-Z0-9_-]{6,20}$/.test(videoId) || seen.has(videoId)) continue;
    seen.add(videoId);

    const title = (el.querySelector('#video-title, h3')?.textContent || '').trim() || 'YouTube Video';
    const channelName = (el.querySelector('ytd-channel-name a, #channel-name a, .ytd-channel-name')?.textContent || '').trim() || null;
    const durationText = (el.querySelector('ytd-thumbnail-overlay-time-status-renderer #text, span.ytd-thumbnail-overlay-time-status-renderer')?.textContent || '').trim() || null;

    items.push({
      videoId,
      title,
      channelName,
      durationText,
      url: 'https://www.youtube.com/watch?v=' + videoId,
      thumbnailUrl: 'https://i.ytimg.com/vi/' + videoId + '/hqdefault.jpg'
    });
  }
  return items;
}

async function runInTab(tabId, func, args = []) {
  const results = await chrome.scripting.executeScript({
    target: { tabId },
    world: 'MAIN',
    func,
    args
  });
  return results?.[0]?.result;
}

function resolveSafeWatchUrl(params = {}) {
  if (typeof params.videoId === 'string' && /^[a-zA-Z0-9_-]{6,20}$/.test(params.videoId.trim())) {
    return `https://www.youtube.com/watch?v=${params.videoId.trim()}`;
  }
  if (typeof params.url === 'string' && params.url.trim()) {
    const parsed = new URL(params.url.trim());
    if (parsed.protocol !== 'https:' || !ALLOWED_YOUTUBE_HOSTS.has(parsed.hostname.toLowerCase())) {
      const err = new Error('Only https:// YouTube video URLs are permitted.');
      err.code = 'INVALID_VIDEO_URL';
      throw err;
    }
    return parsed.toString();
  }
  const err = new Error('A valid YouTube videoId or YouTube URL is required.');
  err.code = 'INVALID_VIDEO_PARAMS';
  throw err;
}

function waitForTabComplete(tabId, timeoutMs = 6000) {
  return new Promise((resolve) => {
    const timer = setTimeout(() => {
      chrome.tabs.onUpdated.removeListener(listener);
      resolve();
    }, timeoutMs);

    const listener = (updatedId, changeInfo) => {
      if (updatedId === tabId && changeInfo.status === 'complete') {
        clearTimeout(timer);
        chrome.tabs.onUpdated.removeListener(listener);
        resolve();
      }
    };
    chrome.tabs.onUpdated.addListener(listener);
  });
}

async function getPlayerStatusForActiveTab() {
  const tabId = await ensureActiveYouTubeTab({ createIfMissing: false });
  const tab = await chrome.tabs.get(tabId);
  const res = await runInTab(tabId, pageExecutePlayerScript, ['get_player_status', {}]);
  return {
    ...(res?.status || {}),
    tabId: String(tab.id),
    tabTitle: tab.title || 'YouTube'
  };
}

async function handleCommand(action, params = {}) {
  switch (action) {
    case 'ping': {
      const { activeTabId, tabs } = await listYouTubeTabs();
      return {
        pong: true,
        browser: getBrowserLabel(),
        activeTabId,
        tabCount: tabs.length,
        timestamp: new Date().toISOString()
      };
    }

    case 'get_server_status': {
      const { activeTabId, tabs } = await listYouTubeTabs();
      return {
        serverName: getBrowserLabel(),
        protocolVersion: PROTOCOL_VERSION,
        browserConnected: true,
        cdpStatus: 'extension_ready',
        activeTabId,
        youtubeTabs: tabs
      };
    }

    case 'list_youtube_tabs': {
      const { activeTabId, tabs } = await listYouTubeTabs();
      return {
        browserConnected: true,
        cdpStatus: 'extension_ready',
        activeTabId,
        tabs,
        youtubeTabs: tabs,
        guidance: tabs.length === 0 ? 'Open a YouTube tab in your browser to start controlling playback.' : null
      };
    }

    case 'select_youtube_tab': {
      const targetId = Number(params?.tabId);
      if (!Number.isInteger(targetId)) {
        const err = new Error('Invalid tabId.');
        err.code = 'INVALID_TAB_ID';
        throw err;
      }
      await chrome.tabs.update(targetId, { active: true });
      controlledTabId = String(targetId);
      const { activeTabId, tabs } = await listYouTubeTabs();
      lastStatusSignature = null;
      void emitStatusSnapshot(true);
      return { activeTabId, tabs };
    }

    case 'search_youtube': {
      const query = String(params?.query || '').trim();
      if (!query) {
        const err = new Error('Search query cannot be empty.');
        err.code = 'INVALID_QUERY';
        throw err;
      }
      const searchUrl = `https://www.youtube.com/results?search_query=${encodeURIComponent(query)}`;
      const tabId = await ensureActiveYouTubeTab({ createIfMissing: true, initialUrl: searchUrl });
      const currentTab = await chrome.tabs.get(tabId);
      if (currentTab.url !== searchUrl) {
        const done = waitForTabComplete(tabId, 6000);
        await chrome.tabs.update(tabId, { url: searchUrl, active: true });
        await done;
      }

      let items = [];
      const deadline = Date.now() + 6500;
      while (Date.now() < deadline) {
        try {
          items = await runInTab(tabId, pageScrapeSearchScript, []);
          if (Array.isArray(items) && items.length > 0) break;
        } catch {}
        await new Promise((r) => setTimeout(r, 350));
      }

      return {
        query,
        tabId: String(tabId),
        results: Array.isArray(items) ? items : []
      };
    }

    case 'select_video': {
      const watchUrl = resolveSafeWatchUrl(params);
      const tabId = await ensureActiveYouTubeTab({ createIfMissing: true, initialUrl: watchUrl });
      const done = waitForTabComplete(tabId, 6000);
      await chrome.tabs.update(tabId, { url: watchUrl, active: true });
      await done;
      await new Promise((r) => setTimeout(r, 450));
      const status = await getPlayerStatusForActiveTab().catch(() => ({
        hasVideo: false,
        url: watchUrl,
        tabId: String(tabId)
      }));
      return { navigatedUrl: watchUrl, ...status };
    }

    case 'get_player_status':
      return getPlayerStatusForActiveTab();

    case 'get_chapters_and_queue': {
      const tabId = await ensureActiveYouTubeTab({ createIfMissing: false });
      const res = await runInTab(tabId, pageExecutePlayerScript, ['get_chapters_and_queue', {}]);
      return {
        tabId: String(tabId),
        chapters: Array.isArray(res?.chapters) ? res.chapters : [],
        queue: Array.isArray(res?.queue) ? res.queue : []
      };
    }

    case 'disconnect':
      disconnectSocket(true);
      return { disconnected: true };

    default: {
      const tabId = await ensureActiveYouTubeTab({ createIfMissing: false });
      const tab = await chrome.tabs.get(tabId);
      const res = await runInTab(tabId, pageExecutePlayerScript, [action, params || {}]);
      if (!res?.ok) {
        const err = new Error(res?.message || `Failed to run action "${action}".`);
        err.code = res?.code || 'COMMAND_EXECUTION_FAILED';
        throw err;
      }
      return {
        ...(res.status || {}),
        tabId: String(tab.id),
        tabTitle: tab.title || 'YouTube'
      };
    }
  }
}

async function emitStatusSnapshot(force = false) {
  if (!ws || ws.readyState !== WebSocket.OPEN || connectionStatus !== 'connected') {
    return;
  }
  try {
    const { activeTabId, tabs } = await listYouTubeTabs();
    let player = null;
    if (activeTabId) {
      player = await getPlayerStatusForActiveTab().catch(() => null);
    }
    const payload = {
      browserConnected: true,
      cdpStatus: 'extension_ready',
      activeTabId,
      youtubeTabs: tabs,
      guidance: tabs.length === 0 ? 'Open a YouTube tab in your browser to start controlling playback.' : null,
      player
    };

    const quantizedTime = player ? Math.floor(player.currentTime || 0) : 0;
    const signature = JSON.stringify({
      activeTabId,
      tabCount: tabs.length,
      videoId: player?.videoId,
      playing: player?.playing,
      paused: player?.paused,
      volume: player?.volume,
      muted: player?.muted,
      playbackSpeed: player?.playbackSpeed,
      isFullscreen: player?.isFullscreen,
      isTheaterMode: player?.isTheaterMode,
      subtitlesEnabled: player?.subtitlesEnabled,
      quantizedTime
    });

    if (!force && signature === lastStatusSignature) {
      return;
    }
    lastStatusSignature = signature;

    ws.send(
      JSON.stringify({
        type: 'event',
        event: 'player_status',
        timestamp: new Date().toISOString(),
        data: payload
      })
    );
  } catch {
    // Ignore transient scripting errors while tab navigates
  }
}

function stopTimers() {
  if (keepAliveTimer) {
    clearInterval(keepAliveTimer);
    keepAliveTimer = null;
  }
  if (statusPollTimer) {
    clearInterval(statusPollTimer);
    statusPollTimer = null;
  }
}

function disconnectSocket(userRequested = false) {
  manualDisconnect = userRequested;
  if (reconnectTimer) {
    clearTimeout(reconnectTimer);
    reconnectTimer = null;
  }
  stopTimers();
  if (ws) {
    try {
      ws.close(1000, 'Extension disconnected');
    } catch {}
    ws = null;
  }
  connectionStatus = 'disconnected';
  lastStatusSignature = null;
  if (userRequested) {
    chrome.storage.local.set({ autoConnect: false });
  }
}

function scheduleReconnect() {
  if (manualDisconnect || reconnectTimer) return;
  reconnectTimer = setTimeout(async () => {
    reconnectTimer = null;
    const stored = await chrome.storage.local.get(['phoneHost', 'phonePort', 'pairingToken', 'autoConnect']);
    if (stored.autoConnect && stored.phoneHost && stored.pairingToken) {
      await connectToPhone({
        host: stored.phoneHost,
        port: stored.phonePort || 8765,
        token: stored.pairingToken
      });
    }
  }, 4000);
}

async function connectToPhone({ host, port = 8765, pin = null, token = null }) {
  const cleanHost = String(host || '').trim();
  const cleanPort = Number(port) || 8765;
  if (!cleanHost) {
    lastError = 'Enter your Android phone IP address.';
    connectionStatus = 'error';
    return;
  }

  disconnectSocket(false);
  manualDisconnect = false;
  pendingPin = pin ? String(pin).trim() : null;
  connectionStatus = 'connecting';
  lastError = null;

  await chrome.storage.local.set({
    phoneHost: cleanHost,
    phonePort: cleanPort
  });

  try {
    ws = new WebSocket(`ws://${cleanHost}:${cleanPort}`);
  } catch (err) {
    connectionStatus = 'error';
    lastError = err?.message || 'Unable to open WebSocket.';
    scheduleReconnect();
    return;
  }

  ws.onopen = () => {
    keepAliveTimer = setInterval(() => {
      if (ws && ws.readyState === WebSocket.OPEN) {
        ws.send(JSON.stringify({ type: 'ping' }));
      }
    }, 18000);
  };

  ws.onmessage = async (event) => {
    let msg;
    try {
      msg = JSON.parse(String(event.data));
    } catch {
      return;
    }

    if (msg.type === 'hello') {
      const stored = await chrome.storage.local.get(['pairingToken']);
      const authPayload = {
        type: 'auth',
        deviceName: `${getBrowserLabel()} Extension`
      };
      if (pendingPin) {
        authPayload.pin = pendingPin;
      } else if (token || stored.pairingToken) {
        authPayload.token = token || stored.pairingToken;
      }
      ws.send(JSON.stringify(authPayload));
      return;
    }

    if (msg.type === 'auth_result') {
      if (msg.success) {
        connectionStatus = 'connected';
        lastError = null;
        pendingPin = null;
        if (msg.token) {
          await chrome.storage.local.set({ pairingToken: msg.token, autoConnect: true });
        } else {
          await chrome.storage.local.set({ autoConnect: true });
        }
        chrome.alarms.create(KEEPALIVE_ALARM, { periodInMinutes: 0.5 });
        lastStatusSignature = null;
        void emitStatusSnapshot(true);
        statusPollTimer = setInterval(() => void emitStatusSnapshot(false), 1000);
      } else {
        connectionStatus = 'error';
        lastError = msg.error || 'Authentication failed. Check your 6-digit PIN.';
        if (!pendingPin) {
          await chrome.storage.local.remove('pairingToken');
        }
        pendingPin = null;
        disconnectSocket(true);
        connectionStatus = 'error';
      }
      return;
    }

    if (msg.type === 'pong') {
      const pingId = msg.id ? String(msg.id) : null;
      if (pingId && pendingPhonePings.has(pingId)) {
        const resolver = pendingPhonePings.get(pingId);
        pendingPhonePings.delete(pingId);
        resolver(true);
      } else if (pendingPhonePings.size > 0) {
        const firstKey = pendingPhonePings.keys().next().value;
        const resolver = pendingPhonePings.get(firstKey);
        pendingPhonePings.delete(firstKey);
        resolver(true);
      }
      return;
    }

    if (msg.type === 'command') {
      const requestId = msg.requestId || null;
      const action = msg.action || '';
      try {
        const result = await handleCommand(action, msg.params || {});
        if (ws && ws.readyState === WebSocket.OPEN) {
          ws.send(
            JSON.stringify({
              type: 'response',
              requestId,
              success: true,
              action,
              result,
              error: null
            })
          );
        }
      } catch (err) {
        if (ws && ws.readyState === WebSocket.OPEN) {
          ws.send(
            JSON.stringify({
              type: 'response',
              requestId,
              success: false,
              action,
              result: null,
              error: {
                code: err?.code || 'COMMAND_ERROR',
                message: err?.message || 'Unable to execute command.'
              }
            })
          );
        }
      }
    }
  };

  ws.onerror = () => {
    if (connectionStatus !== 'connected') {
      lastError = `Cannot reach ${cleanHost}:${cleanPort}. Ensure phone and PC are on the same Wi-Fi and Android host mode is active.`;
    }
  };

  ws.onclose = (event) => {
    stopTimers();
    ws = null;
    if (event?.code === 4000 || event?.code === 4001) {
      manualDisconnect = true;
      chrome.storage.local.set({ autoConnect: false });
    }
    if (!manualDisconnect && connectionStatus !== 'error') {
      connectionStatus = 'disconnected';
      scheduleReconnect();
    } else if (manualDisconnect) {
      connectionStatus = 'disconnected';
    }
  };
}

chrome.runtime.onMessage.addListener((message, _sender, sendResponse) => {
  (async () => {
    if (message?.type === 'GET_STATE') {
      const stored = await chrome.storage.local.get(['phoneHost', 'phonePort', 'pairingToken']);
      const { activeTabId, tabs } = await listYouTubeTabs();
      sendResponse({
        status: connectionStatus,
        error: lastError,
        phoneHost: stored.phoneHost || '',
        phonePort: stored.phonePort || 8765,
        hasSavedToken: Boolean(stored.pairingToken),
        activeTabId,
        tabs
      });
      return;
    }

    if (message?.type === 'CONNECT') {
      await connectToPhone({
        host: message.host,
        port: message.port,
        pin: message.pin || null
      });
      sendResponse({ ok: true });
      return;
    }

    if (message?.type === 'DISCONNECT') {
      disconnectSocket(true);
      sendResponse({ ok: true });
      return;
    }

    if (message?.type === 'SELECT_TAB') {
      controlledTabId = String(message.tabId);
      await chrome.tabs.update(Number(message.tabId), { active: true }).catch(() => {});
      void emitStatusSnapshot(true);
      sendResponse({ ok: true });
      return;
    }

    if (message?.type === 'PING_PHONE') {
      if (!ws || ws.readyState !== WebSocket.OPEN || connectionStatus !== 'connected') {
        sendResponse({ ok: false, error: 'Connect to the Android app first.' });
        return;
      }
      const pingId = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
      const startedAt = Date.now();
      const ok = await new Promise((resolve) => {
        const timer = setTimeout(() => {
          pendingPhonePings.delete(pingId);
          resolve(false);
        }, 4000);
        pendingPhonePings.set(pingId, (success) => {
          clearTimeout(timer);
          resolve(success);
        });
        try {
          ws.send(JSON.stringify({ type: 'ping', id: pingId }));
        } catch {
          clearTimeout(timer);
          pendingPhonePings.delete(pingId);
          resolve(false);
        }
      });
      const latencyMs = Math.max(1, Date.now() - startedAt);
      sendResponse(
        ok
          ? { ok: true, latencyMs }
          : { ok: false, error: 'Phone did not reply to ping in time.' }
      );
      return;
    }
  })();
  return true;
});

chrome.alarms.onAlarm.addListener(async (alarm) => {
  if (alarm.name !== KEEPALIVE_ALARM) return;
  if (!ws || ws.readyState === WebSocket.CLOSED) {
    const stored = await chrome.storage.local.get(['phoneHost', 'phonePort', 'pairingToken', 'autoConnect']);
    if (stored.autoConnect && stored.phoneHost && stored.pairingToken && !manualDisconnect) {
      await connectToPhone({
        host: stored.phoneHost,
        port: stored.phonePort || 8765,
        token: stored.pairingToken
      });
    }
  }
});

chrome.tabs.onUpdated.addListener((tabId, changeInfo, tab) => {
  if (
    connectionStatus === 'connected' &&
    String(tabId) === String(controlledTabId) &&
    (changeInfo.status === 'complete' || changeInfo.title) &&
    (tab.url || '').includes('youtube.com')
  ) {
    void emitStatusSnapshot(true);
  }
});

chrome.tabs.onRemoved.addListener((tabId) => {
  if (String(tabId) === String(controlledTabId)) {
    controlledTabId = null;
    if (connectionStatus === 'connected') {
      void emitStatusSnapshot(true);
    }
  }
});

chrome.runtime.onStartup.addListener(async () => {
  const stored = await chrome.storage.local.get(['phoneHost', 'phonePort', 'pairingToken', 'autoConnect']);
  if (stored.autoConnect && stored.phoneHost && stored.pairingToken) {
    await connectToPhone({
      host: stored.phoneHost,
      port: stored.phonePort || 8765,
      token: stored.pairingToken
    });
  }
});
