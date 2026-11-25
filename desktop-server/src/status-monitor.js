export class StatusMonitor {
  constructor({
    gateway,
    browserManager,
    youtubeController,
    pollIntervalMs = 1000
  }) {
    this.gateway = gateway;
    this.browserManager = browserManager;
    this.youtubeController = youtubeController;
    this.pollIntervalMs = pollIntervalMs;

    this.timer = null;
    this.isPolling = false;
    this.lastSignature = null;
    this.lastStatus = null;
  }

  buildSignature(snapshot) {
    if (!snapshot) return 'none';
    const p = snapshot.player || {};
    return [
      snapshot.browserConnected ? '1' : '0',
      snapshot.cdpStatus || '',
      snapshot.activeTabId || '',
      p.hasVideo ? '1' : '0',
      p.playing ? '1' : '0',
      p.paused ? '1' : '0',
      p.videoId || '',
      Math.floor(p.currentTime || 0),
      Math.floor(p.duration || 0),
      p.volume ?? '',
      p.muted ? '1' : '0',
      p.playbackSpeed ?? '',
      p.isFullscreen ? '1' : '0',
      p.isTheaterMode ? '1' : '0',
      p.subtitlesEnabled ? '1' : '0',
      p.adPlaying ? '1' : '0',
      p.title || ''
    ].join('|');
  }

  async pollOnce() {
    if (this.isPolling) {
      return null;
    }

    const connectedClients = this.gateway.getConnectedDevices();
    if (connectedClients.length === 0) {
      return null;
    }

    this.isPolling = true;
    try {
      const browserSnapshot = await this.browserManager.refreshState();
      let player = null;

      if (browserSnapshot.browserConnected && browserSnapshot.activeTabId) {
        try {
          player = await this.youtubeController.getPlayerStatus();
        } catch {
          player = null;
        }
      }

      const payload = {
        browserConnected: browserSnapshot.browserConnected,
        cdpStatus: browserSnapshot.cdpStatus,
        activeTabId: browserSnapshot.activeTabId,
        activeYoutubeTab: browserSnapshot.activeYoutubeTab,
        youtubeTabs: browserSnapshot.youtubeTabs,
        player
      };

      const signature = this.buildSignature(payload);
      if (signature !== this.lastSignature) {
        this.lastSignature = signature;
        this.lastStatus = payload;
        this.gateway.broadcast({
          type: 'event',
          event: 'player_status',
          timestamp: new Date().toISOString(),
          data: payload
        });
      }

      return payload;
    } finally {
      this.isPolling = false;
    }
  }

  start() {
    if (this.timer) {
      return;
    }
    this.timer = setInterval(() => {
      void this.pollOnce();
    }, this.pollIntervalMs);
    this.timer.unref?.();
  }

  stop() {
    if (this.timer) {
      clearInterval(this.timer);
      this.timer = null;
    }
  }
}
