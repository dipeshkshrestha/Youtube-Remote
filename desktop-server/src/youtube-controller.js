function createControllerError(code, message) {
  const err = new Error(message);
  err.code = code;
  return err;
}

function isTransientCdpError(err) {
  const msg = String(err?.message || '').toLowerCase();
  return (
    msg.includes('execution context was destroyed') ||
    msg.includes('cannot find context') ||
    msg.includes('inspected target navigated') ||
    msg.includes('cdp tab session closed')
  );
}

async function withRetry(fn, { maxAttempts = 2, delayMs = 200 } = {}) {
  let lastError;
  for (let attempt = 1; attempt <= maxAttempts; attempt++) {
    try {
      return await fn();
    } catch (err) {
      lastError = err;
      if (attempt < maxAttempts && isTransientCdpError(err)) {
        await new Promise((resolve) => setTimeout(resolve, delayMs));
        continue;
      }
      throw err;
    }
  }
  throw lastError;
}

function buildSharedDomHelpers() {
  return `
    const findVideo = () => {
      return (
        document.querySelector('#movie_player video.html5-main-video') ||
        document.querySelector('video.html5-main-video') ||
        document.querySelector('#movie_player video') ||
        document.querySelector('video')
      );
    };

    const findPlayerRoot = () => {
      return (
        document.querySelector('#movie_player') ||
        document.querySelector('.html5-video-player')
      );
    };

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
        if (u.hostname === 'youtu.be') {
          return u.pathname.split('/').filter(Boolean)[0] || null;
        }
        if (u.pathname === '/watch') {
          return u.searchParams.get('v');
        }
        if (u.pathname.startsWith('/shorts/')) {
          return u.pathname.split('/')[2] || null;
        }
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
      const title = rawTitle.replace(/\\s*-\\s*YouTube$/i, '').trim() || 'YouTube';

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
  `;
}

function buildStatusScript() {
  return `(() => {
    ${buildSharedDomHelpers()}
    return { ok: true, status: readStatus() };
  })()`;
}

function buildActionScript(action, params = {}) {
  const safeParams = JSON.stringify(params);
  return `(async () => {
    ${buildSharedDomHelpers()}
    const params = ${safeParams};
    const action = ${JSON.stringify(action)};
    const video = findVideo();
    const player = findPlayerRoot();

    const requireVideo = () => {
      if (!video) {
        return {
          ok: false,
          code: 'NO_ACTIVE_VIDEO',
          message: 'No YouTube HTML5 video player was found on the active tab.'
        };
      }
      return null;
    };

    switch (action) {
      case 'play': {
        const missing = requireVideo();
        if (missing) return missing;
        if (video.paused) {
          await video.play();
        }
        return { ok: true, status: readStatus() };
      }
      case 'pause': {
        const missing = requireVideo();
        if (missing) return missing;
        video.pause();
        return { ok: true, status: readStatus() };
      }
      case 'play_pause': {
        const missing = requireVideo();
        if (missing) return missing;
        if (video.paused || video.ended) {
          await video.play();
        } else {
          video.pause();
        }
        return { ok: true, status: readStatus() };
      }
      case 'seek_forward': {
        const missing = requireVideo();
        if (missing) return missing;
        const step = typeof params.seconds === 'number' ? params.seconds : 10;
        const maxDur = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : Infinity;
        video.currentTime = Math.min(maxDur, (video.currentTime || 0) + step);
        return { ok: true, status: readStatus() };
      }
      case 'seek_backward': {
        const missing = requireVideo();
        if (missing) return missing;
        const step = typeof params.seconds === 'number' ? params.seconds : 10;
        video.currentTime = Math.max(0, (video.currentTime || 0) - step);
        return { ok: true, status: readStatus() };
      }
      case 'seek_to': {
        const missing = requireVideo();
        if (missing) return missing;
        const maxDur = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : params.seconds;
        video.currentTime = Math.max(0, Math.min(maxDur, params.seconds));
        return { ok: true, status: readStatus() };
      }
      case 'volume_up': {
        const missing = requireVideo();
        if (missing) return missing;
        const step = typeof params.step === 'number' ? params.step : 10;
        video.muted = false;
        video.volume = Math.min(1, Math.max(0, (video.volume || 0) + step / 100));
        return { ok: true, status: readStatus() };
      }
      case 'volume_down': {
        const missing = requireVideo();
        if (missing) return missing;
        const step = typeof params.step === 'number' ? params.step : 10;
        video.volume = Math.max(0, Math.min(1, (video.volume || 0) - step / 100));
        if (video.volume === 0) video.muted = true;
        return { ok: true, status: readStatus() };
      }
      case 'set_volume': {
        const missing = requireVideo();
        if (missing) return missing;
        const level = Math.max(0, Math.min(100, params.volume));
        video.volume = level / 100;
        video.muted = level === 0;
        return { ok: true, status: readStatus() };
      }
      case 'mute': {
        const missing = requireVideo();
        if (missing) return missing;
        video.muted = true;
        return { ok: true, status: readStatus() };
      }
      case 'unmute': {
        const missing = requireVideo();
        if (missing) return missing;
        video.muted = false;
        if (video.volume === 0) video.volume = 0.5;
        return { ok: true, status: readStatus() };
      }
      case 'set_playback_speed': {
        const missing = requireVideo();
        if (missing) return missing;
        video.playbackRate = Math.max(0.25, Math.min(2.0, params.speed));
        return { ok: true, status: readStatus() };
      }
      case 'fullscreen': {
        const missing = requireVideo();
        if (missing) return missing;
        const btn = document.querySelector('.ytp-fullscreen-button');
        if (btn && isVisible(btn)) {
          btn.click();
          return { ok: true, status: readStatus() };
        }
        try {
          if (document.fullscreenElement || document.webkitFullscreenElement) {
            if (document.exitFullscreen) await document.exitFullscreen();
          } else if (player?.requestFullscreen) {
            await player.requestFullscreen();
          } else if (video.requestFullscreen) {
            await video.requestFullscreen();
          } else {
            return { ok: false, needsKeyFallback: 'f' };
          }
          return { ok: true, status: readStatus() };
        } catch {
          return { ok: false, needsKeyFallback: 'f' };
        }
      }
      case 'toggle_theater_mode': {
        const btn = document.querySelector('.ytp-size-button');
        if (btn && isVisible(btn)) {
          btn.click();
          return { ok: true, status: readStatus() };
        }
        return { ok: false, needsKeyFallback: 't' };
      }
      case 'toggle_subtitles': {
        const missing = requireVideo();
        if (missing) return missing;
        const btn = document.querySelector('.ytp-subtitles-button');
        if (btn && btn.getAttribute('aria-disabled') !== 'true') {
          btn.click();
          return { ok: true, status: readStatus() };
        }
        if (video.textTracks && video.textTracks.length > 0) {
          const anyShowing = Array.from(video.textTracks).some((t) => t.mode === 'showing');
          for (let i = 0; i < video.textTracks.length; i++) {
            video.textTracks[i].mode = anyShowing ? 'disabled' : (i === 0 ? 'showing' : 'disabled');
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
          message: 'No next video is available in this playback queue.'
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
          message: 'Action "' + action + '" is not handled by YouTubeController.'
        };
    }
  })()`;
}

function buildSearchScrapeScript() {
  return `(() => {
    const items = [];
    const seen = new Set();
    const renderers = document.querySelectorAll('ytd-video-renderer, ytm-video-with-context-renderer');
    for (const el of renderers) {
      if (items.length >= 15) break;
      const link = el.querySelector('a#video-title, a#thumbnail, a[href*="/watch?v="]');
      const href = link?.getAttribute('href') || '';
      let videoId = null;
      try {
        const parsed = new URL(href, 'https://www.youtube.com');
        videoId = parsed.searchParams.get('v');
      } catch {}
      if (!videoId || !/^[a-zA-Z0-9_-]{6,20}$/.test(videoId) || seen.has(videoId)) continue;
      seen.add(videoId);

      const titleEl = el.querySelector('#video-title, h3');
      const title = (titleEl?.textContent || '').trim() || 'YouTube Video';
      const channelEl = el.querySelector('ytd-channel-name a, #channel-name a, .ytd-channel-name');
      const channelName = (channelEl?.textContent || '').trim() || null;
      const durEl = el.querySelector('ytd-thumbnail-overlay-time-status-renderer #text, span.ytd-thumbnail-overlay-time-status-renderer');
      const durationText = (durEl?.textContent || '').trim() || null;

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
  })()`;
}

function buildChaptersAndQueueScript() {
  return `(() => {
    const parseTimeTextToSeconds = (text) => {
      const clean = String(text || '').trim();
      const parts = clean.split(':').map((p) => Number(p));
      if (parts.length < 2 || parts.length > 3 || parts.some((n) => !Number.isFinite(n) || n < 0)) {
        return null;
      }
      if (parts.length === 2) return parts[0] * 60 + parts[1];
      return parts[0] * 3600 + parts[1] * 60 + parts[2];
    };

    const chapters = [];
    const seenChapters = new Set();
    const chapterEls = document.querySelectorAll(
      'ytd-macro-markers-list-item-renderer, ytd-chapter-renderer'
    );
    for (const el of chapterEls) {
      if (chapters.length >= 60) break;
      const titleEl = el.querySelector('h4, #details h4, #chapter-title, .macro-markers');
      const timeEl = el.querySelector('#time, .time, ytd-macro-markers-list-item-renderer #time');
      const title = (titleEl?.textContent || '').trim();
      const timeText = (timeEl?.textContent || '').trim();
      const timeSeconds = parseTimeTextToSeconds(timeText);
      if (!title || timeSeconds === null) continue;
      const key = timeSeconds + ':' + title;
      if (seenChapters.has(key)) continue;
      seenChapters.add(key);
      chapters.push({ title, timeSeconds, timeText });
    }

    const queue = [];
    const seenQueue = new Set();
    const queueEls = document.querySelectorAll(
      'ytd-playlist-panel-video-renderer, ytd-compact-video-renderer'
    );
    for (const el of queueEls) {
      if (queue.length >= 20) break;
      const link = el.querySelector('a#wc-endpoint, a#thumbnail, a[href*="/watch?v="]');
      const href = link?.getAttribute('href') || '';
      let videoId = null;
      try {
        const parsed = new URL(href, 'https://www.youtube.com');
        videoId = parsed.searchParams.get('v');
      } catch {}
      if (!videoId || !/^[a-zA-Z0-9_-]{6,20}$/.test(videoId) || seenQueue.has(videoId)) continue;
      seenQueue.add(videoId);

      const titleEl = el.querySelector('#video-title, h3');
      const title = (titleEl?.textContent || '').trim() || 'YouTube Video';
      const channelEl = el.querySelector('#channel-name a, #byline, .ytd-channel-name');
      const channelName = (channelEl?.textContent || '').trim() || null;
      const durEl = el.querySelector(
        'ytd-thumbnail-overlay-time-status-renderer #text, span.ytd-thumbnail-overlay-time-status-renderer'
      );
      const durationText = (durEl?.textContent || '').trim() || null;

      queue.push({
        videoId,
        title,
        channelName,
        durationText,
        url: 'https://www.youtube.com/watch?v=' + videoId,
        thumbnailUrl: 'https://i.ytimg.com/vi/' + videoId + '/hqdefault.jpg'
      });
    }

    return { chapters, queue };
  })()`;
}

export class YouTubeController {
  constructor(browserManager) {
    this.browserManager = browserManager;
  }

  async getPlayerStatus() {
    const { tab, session } = await this.browserManager.getActiveTabSession();
    const response = await withRetry(() =>
      session.evaluate(buildStatusScript(), { userGesture: false, timeoutMs: 4000 })
    );
    return {
      ...(response?.status || {}),
      tabId: tab.tabId,
      tabTitle: tab.title
    };
  }

  async getChaptersAndQueue() {
    const { tab, session } = await this.browserManager.getActiveTabSession();
    const data = await withRetry(() =>
      session.evaluate(buildChaptersAndQueueScript(), { userGesture: false, timeoutMs: 4000 })
    );
    return {
      tabId: tab.tabId,
      chapters: Array.isArray(data?.chapters) ? data.chapters : [],
      queue: Array.isArray(data?.queue) ? data.queue : []
    };
  }

  async executePlaybackAction(action, params = {}) {
    if (action === 'get_player_status') {
      return this.getPlayerStatus();
    }

    if (action === 'get_chapters_and_queue') {
      return this.getChaptersAndQueue();
    }

    if (action === 'search_youtube') {
      return this.searchYouTube(params.query);
    }

    if (action === 'select_video') {
      return this.selectVideo(params);
    }

    const { tab, session } = await this.browserManager.getActiveTabSession();
    let result = await withRetry(() =>
      session.evaluate(buildActionScript(action, params), {
        userGesture: true,
        timeoutMs: 5000
      })
    );

    if (result?.needsKeyFallback) {
      const key = result.needsKeyFallback;
      const vk = key.toUpperCase().charCodeAt(0);
      await session.dispatchKey({
        key,
        code: `Key${key.toUpperCase()}`,
        windowsVirtualKeyCode: vk
      });
      await new Promise((resolve) => setTimeout(resolve, 120));
      const status = await this.getPlayerStatus();
      return status;
    }

    if (!result?.ok) {
      throw createControllerError(
        result?.code || 'COMMAND_EXECUTION_FAILED',
        result?.message || `Failed to execute YouTube action "${action}".`
      );
    }

    return {
      ...(result.status || {}),
      tabId: tab.tabId,
      tabTitle: tab.title
    };
  }

  resolveSafeWatchUrl({ videoId, url }) {
    if (typeof videoId === 'string' && /^[a-zA-Z0-9_-]{6,20}$/.test(videoId.trim())) {
      return `https://www.youtube.com/watch?v=${videoId.trim()}`;
    }
    if (typeof url === 'string' && url.trim()) {
      let parsed;
      try {
        parsed = new URL(url.trim());
      } catch {
        throw createControllerError('INVALID_VIDEO_URL', 'Invalid video URL.');
      }
      const allowedHosts = new Set([
        'www.youtube.com',
        'youtube.com',
        'm.youtube.com',
        'music.youtube.com',
        'youtu.be'
      ]);
      if (parsed.protocol !== 'https:' || !allowedHosts.has(parsed.hostname.toLowerCase())) {
        throw createControllerError(
          'INVALID_VIDEO_URL',
          'Only https:// YouTube video URLs are permitted.'
        );
      }
      return parsed.toString();
    }
    throw createControllerError(
      'INVALID_VIDEO_PARAMS',
      'A valid YouTube videoId or YouTube URL is required.'
    );
  }

  async searchYouTube(query) {
    const cleanQuery = String(query || '').trim();
    if (!cleanQuery) {
      throw createControllerError('INVALID_QUERY', 'Search query cannot be empty.');
    }

    const { tab, session } = await this.browserManager.getActiveTabSession();
    const searchUrl = `https://www.youtube.com/results?search_query=${encodeURIComponent(cleanQuery)}`;
    await session.navigate(searchUrl, 8000);

    let results = [];
    const deadline = Date.now() + 6000;
    while (Date.now() < deadline) {
      try {
        results = await session.evaluate(buildSearchScrapeScript(), {
          userGesture: false,
          timeoutMs: 3000
        });
        if (Array.isArray(results) && results.length > 0) {
          break;
        }
      } catch {
        // Page is still loading/navigating; retry until deadline
      }
      await new Promise((resolve) => setTimeout(resolve, 350));
    }

    return {
      query: cleanQuery,
      tabId: tab.tabId,
      results: Array.isArray(results) ? results : []
    };
  }

  async selectVideo(params = {}) {
    const watchUrl = this.resolveSafeWatchUrl(params);
    const { tab, session } = await this.browserManager.getActiveTabSession();
    await session.navigate(watchUrl, 8000);

    await new Promise((resolve) => setTimeout(resolve, 500));
    const status = await this.getPlayerStatus().catch(() => ({
      hasVideo: false,
      url: watchUrl,
      tabId: tab.tabId
    }));

    return {
      navigatedUrl: watchUrl,
      ...status
    };
  }
}
