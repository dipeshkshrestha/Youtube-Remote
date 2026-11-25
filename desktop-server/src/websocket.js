import crypto from 'node:crypto';
import { WebSocket, WebSocketServer } from 'ws';
import { isLocalNetworkAddress, normalizeIp } from './network.js';
import { PROTOCOL_VERSION, buildCommandResponse } from './command-handler.js';

export class WebSocketGateway {
  constructor({
    httpServer,
    serverName,
    pairingManager,
    commandHandler,
    authTimeoutMs = 10000,
    heartbeatIntervalMs = 15000,
    onClientsChanged = null
  }) {
    this.httpServer = httpServer;
    this.serverName = serverName;
    this.pairingManager = pairingManager;
    this.commandHandler = commandHandler;
    this.authTimeoutMs = authTimeoutMs;
    this.heartbeatIntervalMs = heartbeatIntervalMs;
    this.onClientsChanged = onClientsChanged;

    this.clients = new Map();
    this.wss = new WebSocketServer({
      noServer: true,
      maxPayload: 64 * 1024
    });

    this.handleUpgrade = this.handleUpgrade.bind(this);
    this.httpServer.on('upgrade', this.handleUpgrade);

    this.wss.on('connection', (socket, req) => this.handleConnection(socket, req));

    this.heartbeatTimer = setInterval(() => {
      for (const client of this.clients.values()) {
        if (!client.isAlive) {
          client.socket.terminate();
          continue;
        }
        client.isAlive = false;
        if (client.socket.readyState === WebSocket.OPEN) {
          client.socket.ping();
        }
      }
    }, this.heartbeatIntervalMs);
    this.heartbeatTimer.unref?.();
  }

  handleUpgrade(req, socket, head) {
    const remoteAddress = req.socket?.remoteAddress || '';
    if (!isLocalNetworkAddress(remoteAddress)) {
      socket.write(
        'HTTP/1.1 403 Forbidden\r\nContent-Type: text/plain\r\nConnection: close\r\n\r\nLocal network access only.'
      );
      socket.destroy();
      return;
    }

    this.wss.handleUpgrade(req, socket, head, (ws) => {
      this.wss.emit('connection', ws, req);
    });
  }

  sendJson(socket, payload) {
    if (socket.readyState === WebSocket.OPEN) {
      socket.send(JSON.stringify(payload));
    }
  }

  notifyClientsChanged() {
    if (typeof this.onClientsChanged === 'function') {
      this.onClientsChanged(this.getConnectedDevices());
    }
  }

  handleConnection(socket, req) {
    const remoteIp = normalizeIp(req.socket?.remoteAddress || '');
    if (!isLocalNetworkAddress(remoteIp)) {
      socket.close(4003, 'Local network access only.');
      return;
    }

    const clientId = crypto.randomUUID();
    const client = {
      id: clientId,
      socket,
      remoteIp,
      authenticated: false,
      deviceName: null,
      connectedAt: new Date().toISOString(),
      authenticatedAt: null,
      isAlive: true,
      authTimer: null
    };

    this.clients.set(clientId, client);

    client.authTimer = setTimeout(() => {
      if (!client.authenticated && socket.readyState === WebSocket.OPEN) {
        this.sendJson(socket, {
          type: 'auth_result',
          success: false,
          code: 'AUTH_TIMEOUT',
          error: 'Authentication timed out.'
        });
        socket.close(4002, 'Authentication timeout');
      }
    }, this.authTimeoutMs);
    client.authTimer.unref?.();

    socket.on('pong', () => {
      client.isAlive = true;
    });

    socket.on('message', async (data) => {
      await this.handleMessage(client, data);
    });

    socket.on('close', () => {
      clearTimeout(client.authTimer);
      this.clients.delete(clientId);
      this.notifyClientsChanged();
    });

    socket.on('error', () => {
      clearTimeout(client.authTimer);
      this.clients.delete(clientId);
      this.notifyClientsChanged();
    });

    this.sendJson(socket, {
      type: 'hello',
      protocolVersion: PROTOCOL_VERSION,
      serverName: this.serverName,
      authRequired: true,
      authMethods: ['token', 'pin'],
      authTimeoutMs: this.authTimeoutMs
    });
  }

  async handleMessage(client, data) {
    let parsed;
    try {
      const text = Buffer.isBuffer(data) ? data.toString('utf8') : String(data);
      parsed = JSON.parse(text);
    } catch {
      this.sendJson(
        client.socket,
        buildCommandResponse({
          success: false,
          error: {
            code: 'INVALID_JSON',
            message: 'Message must be valid JSON.'
          }
        })
      );
      return;
    }

    if (!client.authenticated) {
      if (!parsed || typeof parsed !== 'object' || parsed.type !== 'auth') {
        this.sendJson(client.socket, {
          type: 'auth_result',
          success: false,
          code: 'AUTH_REQUIRED',
          error: 'Authenticate first using {"type":"auth","token":...} or {"type":"auth","pin":...}.'
        });
        return;
      }

      const authResult = this.pairingManager.authenticate(client.remoteIp, parsed);
      if (!authResult.ok) {
        this.sendJson(client.socket, {
          type: 'auth_result',
          success: false,
          code: authResult.code,
          error: authResult.error
        });
        client.socket.close(4001, 'Authentication failed');
        return;
      }

      clearTimeout(client.authTimer);
      client.authenticated = true;
      client.authenticatedAt = new Date().toISOString();
      const rawDeviceName =
        typeof parsed.deviceName === 'string' ? parsed.deviceName.trim().slice(0, 64) : '';
      client.deviceName = rawDeviceName || `Android (${client.remoteIp})`;

      this.sendJson(client.socket, {
        type: 'auth_result',
        success: true,
        clientId: client.id,
        serverName: this.serverName,
        protocolVersion: PROTOCOL_VERSION,
        authMethod: authResult.method,
        token: authResult.issuedToken
      });
      this.notifyClientsChanged();
      return;
    }

    const response = await this.commandHandler.handle(parsed, {
      clientId: client.id,
      remoteIp: client.remoteIp,
      deviceName: client.deviceName,
      requestDisconnect: () => {
        if (client.socket.readyState === WebSocket.OPEN) {
          client.socket.close(1000, 'Client requested disconnect');
        }
      }
    });

    this.sendJson(client.socket, response);
  }

  getConnectedDevices() {
    const devices = [];
    for (const client of this.clients.values()) {
      if (client.authenticated) {
        devices.push({
          clientId: client.id,
          deviceName: client.deviceName,
          remoteIp: client.remoteIp,
          connectedAt: client.connectedAt,
          authenticatedAt: client.authenticatedAt
        });
      }
    }
    return devices;
  }

  disconnectClient(clientId) {
    const client = this.clients.get(clientId);
    if (!client) {
      return false;
    }
    clearTimeout(client.authTimer);
    client.socket.close(4000, 'Disconnected by desktop host');
    return true;
  }

  disconnectAll(reason = 'Server shutting down') {
    for (const client of this.clients.values()) {
      clearTimeout(client.authTimer);
      if (client.socket.readyState === WebSocket.OPEN) {
        client.socket.close(1001, reason);
      }
    }
    this.clients.clear();
  }

  broadcast(eventPayload) {
    for (const client of this.clients.values()) {
      if (client.authenticated && client.socket.readyState === WebSocket.OPEN) {
        this.sendJson(client.socket, eventPayload);
      }
    }
  }

  async close() {
    clearInterval(this.heartbeatTimer);
    this.httpServer.off('upgrade', this.handleUpgrade);
    this.disconnectAll();
    await new Promise((resolve) => this.wss.close(() => resolve()));
  }
}
