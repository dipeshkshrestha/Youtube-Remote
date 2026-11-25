import dgram from 'node:dgram';
import { isLocalNetworkAddress } from './network.js';

export const DISCOVERY_MAGIC = 'YT_REMOTE_DISCOVER_V1';

export class LanDiscoveryResponder {
  constructor({
    port = 8766,
    host = '0.0.0.0',
    getAnnouncementPayload
  }) {
    this.port = port;
    this.host = host;
    this.getAnnouncementPayload = getAnnouncementPayload;
    this.socket = null;
    this.actualPort = port;
  }

  async start() {
    if (this.socket || this.port === false || this.port === null) {
      return;
    }

    const socket = dgram.createSocket({ type: 'udp4', reuseAddr: true });

    socket.on('message', (msg, rinfo) => {
      if (!isLocalNetworkAddress(rinfo.address)) {
        return;
      }
      const text = msg.toString('utf8').trim();
      if (text !== DISCOVERY_MAGIC) {
        return;
      }

      const payload = JSON.stringify({
        app: 'youtube-remote',
        version: 1,
        ...this.getAnnouncementPayload()
      });

      const buffer = Buffer.from(payload, 'utf8');
      socket.send(buffer, 0, buffer.length, rinfo.port, rinfo.address, () => {});
    });

    socket.on('error', () => {
      // Non-fatal if discovery UDP port is unavailable or already bound
    });

    await new Promise((resolve) => {
      socket.once('listening', () => {
        this.actualPort = socket.address().port;
        resolve();
      });
      socket.once('error', () => {
        resolve();
      });
      socket.bind(this.port, this.host);
    });

    this.socket = socket;
  }

  async stop() {
    if (!this.socket) {
      return;
    }
    const s = this.socket;
    this.socket = null;
    await new Promise((resolve) => {
      try {
        s.close(() => resolve());
      } catch {
        resolve();
      }
    });
  }
}
