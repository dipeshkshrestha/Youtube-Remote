import { spawn } from 'node:child_process';
import fs from 'node:fs';
import {
  detectInstalledBrowsers,
  getDedicatedProfileDir
} from './browser-detector.js';
import {
  CdpTabSession,
  activateCdpTarget,
  fetchCdpTargets,
  fetchCdpVersion
} from './cdp-client.js';
import { YouTubeController } from './youtube-controller.js';

const YOUTUBE_HOSTS = new Set([
  'youtube.com',
  'www.youtube.com',
  'm.youtube.com',
  'music.youtube.com',
  'youtu.be'
]);

export function parseYouTubeTabInfo(urlString) {
  if (typeof urlString !== 'string' || !urlString.trim()) {
    return null;
  }
  let parsed;
  try {
    parsed = new URL(urlString);
  } catch {
    return null;
  }

  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    return null;
  }

  const host = parsed.hostname.toLowerCase();
  if (!YOUTUBE_HOSTS.has(host)) {
    return null;
  }

  let pageType = 'other';
  let videoId = null;

  if (host === 'youtu.be') {
    const slug = parsed.pathname.split('/').filter(Boolean)[0];
    if (slug) {
      pageType = 'watch';
      videoId = slug;
    }
  } else if (parsed.pathname === '/watch') {
    pageType = 'watch';
    videoId = parsed.searchParams.get('v');
  } else if (parsed.pathname.startsWith('/shorts/')) {
    pageType = 'shorts';
    videoId = parsed.pathname.split('/')[2] || null;
  } else if (parsed.pathname === '/results') {
    pageType = 'search';
  } else if (parsed.pathname === '/' || parsed.pathname === '') {
    pageType = 'home';
  }

  return {
    host,
    pageType,
    videoId
  };
}

export class BrowserManager {
  constructor({
    cdpPort = 9222,
    detectBrowsers = detectInstalledBrowsers,
    spawnProcess = spawn,
    fsModule = fs,
    cdpClient = {
      fetchCdpVersion,
      fetchCdpTargets,
      activateCdpTarget,
      createTabSession: (wsUrl) => new CdpTabSession(wsUrl)
    }
  } = {}) {
    this.cdpPort = cdpPort;
    this.detectBrowsers = detectBrowsers;
    this.spawnProcess = spawnProcess;
    this.fsModule = fsModule;
    this.cdpClient = cdpClient;

    this.availableBrowsers = this.detectBrowsers();
    this.activeTabId = null;
    this.tabSessions = new Map();
    this.lastSnapshot = {
      browserConnected: false,
      cdpPort: this.cdpPort,
      cdpStatus: 'unchecked',
      browserInfo: null,
      youtubeTabs: [],
      activeTabId: null,
      activeYoutubeTab: null,
      guidance: null
    };
    this.youtubeController = new YouTubeController(this);
  }

  getAvailableBrowsers() {
    this.availableBrowsers = this.detectBrowsers();
    return this.availableBrowsers;
  }

  buildGuidanceMessage() {
    return (
      `No debugging-enabled Chrome or Edge session detected on 127.0.0.1:${this.cdpPort}. ` +
      'For security, ordinary browser windows started normally do not expose Chrome DevTools Protocol. ' +
      'To control YouTube without touching your existing browser profile, click "Launch Dedicated Browser" ' +
      'in the local desktop companion UI (http://127.0.0.1:<port>) or start Chrome/Edge with ' +
      `--remote-debugging-port=${this.cdpPort} --user-data-dir=<dedicated-profile>.`
    );
  }

  async refreshState() {
    const availableBrowsers = this.getAvailableBrowsers();

    let versionInfo;
    let targets;
    try {
      [versionInfo, targets] = await Promise.all([
        this.cdpClient.fetchCdpVersion(this.cdpPort),
        this.cdpClient.fetchCdpTargets(this.cdpPort)
      ]);
    } catch {
      await this.closeAllTabSessions();
      this.activeTabId = null;
      this.lastSnapshot = {
        browserConnected: false,
        cdpPort: this.cdpPort,
        cdpStatus: 'not_detected',
        browserInfo: null,
        availableBrowsers,
        youtubeTabs: [],
        activeTabId: null,
        activeYoutubeTab: null,
        guidance: this.buildGuidanceMessage()
      };
      return this.lastSnapshot;
    }

    const youtubeTabs = [];
    for (const target of targets) {
      if (!target || target.type !== 'page') continue;
      const yt = parseYouTubeTabInfo(target.url);
      if (!yt) continue;

      youtubeTabs.push({
        tabId: target.id,
        title: target.title || 'YouTube',
        url: target.url,
        pageType: yt.pageType,
        videoId: yt.videoId,
        host: yt.host,
        webSocketDebuggerUrl: target.webSocketDebuggerUrl || null
      });
    }

    const openIds = new Set(youtubeTabs.map((t) => t.tabId));
    for (const [cachedId, session] of this.tabSessions.entries()) {
      if (!openIds.has(cachedId)) {
        await session.close();
        this.tabSessions.delete(cachedId);
      }
    }

    let selectedTab = youtubeTabs.find((t) => t.tabId === this.activeTabId) || null;
    if (!selectedTab && youtubeTabs.length > 0) {
      selectedTab =
        youtubeTabs.find((t) => t.pageType === 'watch' || t.pageType === 'shorts') ||
        youtubeTabs[0];
    }

    this.activeTabId = selectedTab ? selectedTab.tabId : null;

    const sanitizeTab = (tab) =>
      tab
        ? {
            tabId: tab.tabId,
            title: tab.title,
            url: tab.url,
            pageType: tab.pageType,
            videoId: tab.videoId,
            host: tab.host,
            active: tab.tabId === this.activeTabId
          }
        : null;

    const publicTabs = youtubeTabs.map(sanitizeTab);
    const activePublicTab = sanitizeTab(selectedTab);

    this.lastSnapshot = {
      browserConnected: true,
      cdpPort: this.cdpPort,
      cdpStatus: youtubeTabs.length > 0 ? 'ready' : 'no_youtube_tab',
      browserInfo: {
        browser: versionInfo?.Browser || 'Chromium',
        userAgent: versionInfo?.['User-Agent'] || null,
        protocolVersion: versionInfo?.['Protocol-Version'] || null
      },
      availableBrowsers,
      youtubeTabs: publicTabs,
      activeTabId: this.activeTabId,
      activeYoutubeTab: activePublicTab,
      guidance:
        youtubeTabs.length === 0
          ? 'Browser attached via CDP, but no YouTube tab is open. Open https://www.youtube.com in the connected browser.'
          : null,
      _rawTabs: youtubeTabs
    };

    return this.getPublicSnapshot();
  }

  getPublicSnapshot() {
    const { _rawTabs, ...publicView } = this.lastSnapshot;
    return publicView;
  }

  async selectYouTubeTab(tabId) {
    if (typeof tabId !== 'string' || !tabId.trim()) {
      const err = new Error('A valid YouTube tabId is required.');
      err.code = 'INVALID_TAB_ID';
      throw err;
    }

    await this.refreshState();
    if (!this.lastSnapshot.browserConnected) {
      const err = new Error(this.lastSnapshot.guidance);
      err.code = 'BROWSER_NOT_CONNECTED';
      throw err;
    }

    const match = (this.lastSnapshot._rawTabs || []).find(
      (tab) => tab.tabId === tabId.trim()
    );
    if (!match) {
      const err = new Error(`YouTube tab "${tabId}" was not found among open tabs.`);
      err.code = 'TAB_NOT_FOUND';
      throw err;
    }

    await this.cdpClient.activateCdpTarget(this.cdpPort, match.tabId);
    this.activeTabId = match.tabId;
    const updated = await this.refreshState();
    return {
      selectedTab: updated.activeYoutubeTab,
      tabs: updated.youtubeTabs
    };
  }

  async getActiveTabSession() {
    await this.refreshState();
    if (!this.lastSnapshot.browserConnected) {
      const err = new Error(this.lastSnapshot.guidance);
      err.code = 'BROWSER_NOT_CONNECTED';
      throw err;
    }

    const rawTabs = this.lastSnapshot._rawTabs || [];
    const activeRaw = rawTabs.find((t) => t.tabId === this.activeTabId);
    if (!activeRaw) {
      const err = new Error('No open YouTube tab found in the connected browser.');
      err.code = 'NO_YOUTUBE_TAB';
      throw err;
    }

    if (!activeRaw.webSocketDebuggerUrl) {
      const err = new Error(
        'Selected YouTube tab does not expose a CDP WebSocket debugger URL (close DevTools if open on that tab).'
      );
      err.code = 'TAB_DEBUGGER_UNAVAILABLE';
      throw err;
    }

    let session = this.tabSessions.get(activeRaw.tabId);
    if (!session || !session.isOpen()) {
      session = this.cdpClient.createTabSession(activeRaw.webSocketDebuggerUrl);
      await session.connect();
      this.tabSessions.set(activeRaw.tabId, session);
    }

    return { tab: activeRaw, session };
  }

  launchDedicatedBrowser(browserId = 'chrome') {
    const normalizedId = browserId === 'edge' ? 'edge' : 'chrome';
    const available = this.getAvailableBrowsers();
    const browser = available.find((b) => b.id === normalizedId) || available[0];

    if (!browser) {
      const err = new Error(
        'Neither Google Chrome nor Microsoft Edge was detected in standard installation paths.'
      );
      err.code = 'BROWSER_NOT_INSTALLED';
      throw err;
    }

    const profileDir = getDedicatedProfileDir(browser.id);
    this.fsModule.mkdirSync(profileDir, { recursive: true });

    const args = [
      `--remote-debugging-port=${this.cdpPort}`,
      '--remote-debugging-address=127.0.0.1',
      `--user-data-dir=${profileDir}`,
      '--no-first-run',
      '--no-default-browser-check',
      'https://www.youtube.com'
    ];

    const child = this.spawnProcess(browser.executablePath, args, {
      detached: true,
      stdio: 'ignore',
      shell: false
    });
    child.unref?.();

    return {
      launched: true,
      browserId: browser.id,
      browserName: browser.name,
      cdpPort: this.cdpPort,
      profileDir
    };
  }

  async execute(action, params = {}) {
    if (action === 'list_youtube_tabs') {
      const snapshot = await this.refreshState();
      return {
        browserConnected: snapshot.browserConnected,
        browserInfo: snapshot.browserInfo,
        cdpStatus: snapshot.cdpStatus,
        tabs: snapshot.youtubeTabs,
        activeTabId: snapshot.activeTabId,
        activeTab: snapshot.activeYoutubeTab,
        guidance: snapshot.guidance
      };
    }

    if (action === 'select_youtube_tab') {
      return this.selectYouTubeTab(params.tabId);
    }

    return this.youtubeController.executePlaybackAction(action, params);
  }

  async closeAllTabSessions() {
    for (const session of this.tabSessions.values()) {
      await session.close();
    }
    this.tabSessions.clear();
  }
}
