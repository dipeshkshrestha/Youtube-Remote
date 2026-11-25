import assert from 'node:assert/strict';
import dgram from 'node:dgram';
import test from 'node:test';
import WebSocket from 'ws';
import {
  getLocalIpv4Addresses,
  isLocalNetworkAddress,
  isLoopbackAddress,
  normalizeIp
} from '../src/network.js';
import { DISCOVERY_MAGIC } from '../src/discovery.js';
import { createDesktopServer } from '../src/server.js';

function openWsClient(url) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(url);
    const messages = [];
    const waiters = [];

    ws.on('message', (data) => {
      const parsed = JSON.parse(data.toString('utf8'));
      if (parsed.type === 'event') {
        return;
      }
      if (waiters.length > 0) {
        const waiter = waiters.shift();
        waiter(parsed);
      } else {
        messages.push(parsed);
      }
    });

    ws.nextMessage = (timeoutMs = 3000) => {
      if (messages.length > 0) {
        return Promise.resolve(messages.shift());
      }
      return new Promise((res, rej) => {
        const timer = setTimeout(() => {
          rej(new Error(`Timed out waiting for WebSocket message after ${timeoutMs}ms`));
        }, timeoutMs);
        waiters.push((msg) => {
          clearTimeout(timer);
          res(msg);
        });
      });
    };

    ws.waitForClose = (timeoutMs = 3000) => {
      if (ws.readyState === WebSocket.CLOSED) {
        return Promise.resolve({ code: null, reason: '' });
      }
      return new Promise((res, rej) => {
        const timer = setTimeout(() => {
          rej(new Error('Timed out waiting for WebSocket close'));
        }, timeoutMs);
        ws.once('close', (code, reason) => {
          clearTimeout(timer);
          res({ code, reason: reason.toString('utf8') });
        });
      });
    };

    ws.once('open', () => resolve(ws));
    ws.once('error', reject);
  });
}

test('network helpers validate local/private IPs and reject public IPs', () => {
  assert.equal(normalizeIp('::ffff:192.168.1.42'), '192.168.1.42');
  assert.equal(isLoopbackAddress('127.0.0.1'), true);
  assert.equal(isLoopbackAddress('::1'), true);
  assert.equal(isLoopbackAddress('192.168.1.42'), false);

  assert.equal(isLocalNetworkAddress('192.168.1.42'), true);
  assert.equal(isLocalNetworkAddress('::ffff:10.0.0.15'), true);
  assert.equal(isLocalNetworkAddress('172.16.5.9'), true);
  assert.equal(isLocalNetworkAddress('fe80::1ff:fe23:4567:890a%eth0'), true);
  assert.equal(isLocalNetworkAddress('8.8.8.8'), false);
  assert.equal(isLocalNetworkAddress('172.32.0.1'), false);
  assert.equal(isLocalNetworkAddress('2001:4860:4860::8888'), false);
});

test('getLocalIpv4Addresses prioritizes Wi-Fi/Ethernet over virtual adapters', () => {
  const mockInterfaces = {
    'vEthernet (WSL)': [
      { address: '172.24.160.1', netmask: '255.255.240.0', family: 'IPv4', internal: false }
    ],
    'Wi-Fi': [
      { address: '192.168.1.105', netmask: '255.255.255.0', family: 'IPv4', internal: false }
    ],
    Loopback: [
      { address: '127.0.0.1', netmask: '255.0.0.0', family: 'IPv4', internal: true }
    ]
  };

  const results = getLocalIpv4Addresses(mockInterfaces);
  assert.equal(results.length, 2);
  assert.equal(results[0].address, '192.168.1.105');
  assert.equal(results[0].interfaceName, 'Wi-Fi');
});

test('WebSocket pairing, command validation, ping, and status roundtrip', async (t) => {
  const server = await createDesktopServer({
    port: 0,
    discoveryPort: 0,
    host: '127.0.0.1',
    authTimeoutMs: 500,
    heartbeatIntervalMs: 5000,
    maxFailedAuthAttempts: 3,
    authLockoutMs: 5000
  });

  t.after(async () => {
    await server.stop();
  });

  const details = await server.getPairingDetails();
  assert.ok(details.port > 0);
  assert.match(details.pin, /^\d{6}$/);
  assert.equal(details.token.length, 64);
  assert.equal(details.payload.app, 'youtube-remote');
  assert.equal(details.payload.port, details.port);

  const wsUrl = `ws://127.0.0.1:${details.port}`;

  // 1. Token authentication + ping + get_server_status + invalid command
  const client = await openWsClient(wsUrl);
  const hello = await client.nextMessage();
  assert.equal(hello.type, 'hello');
  assert.equal(hello.authRequired, true);

  client.send(
    JSON.stringify({
      type: 'auth',
      token: details.token,
      deviceName: 'Pixel Test Device'
    })
  );

  const authOk = await client.nextMessage();
  assert.equal(authOk.type, 'auth_result');
  assert.equal(authOk.success, true);
  assert.equal(authOk.authMethod, 'token');

  client.send(
    JSON.stringify({
      type: 'command',
      requestId: 'req-1',
      action: 'ping'
    })
  );
  const pingRes = await client.nextMessage();
  assert.equal(pingRes.requestId, 'req-1');
  assert.equal(pingRes.success, true);
  assert.equal(pingRes.action, 'ping');
  assert.equal(pingRes.result.pong, true);

  client.send(
    JSON.stringify({
      type: 'command',
      requestId: 'req-2',
      action: 'get_server_status'
    })
  );
  const statusRes = await client.nextMessage();
  assert.equal(statusRes.requestId, 'req-2');
  assert.equal(statusRes.success, true);
  assert.equal(statusRes.result.connectedDevices.length, 1);
  assert.equal(statusRes.result.connectedDevices[0].deviceName, 'Pixel Test Device');

  // Unknown command should be rejected cleanly
  client.send(
    JSON.stringify({
      type: 'command',
      requestId: 'req-bad',
      action: 'exec_shell'
    })
  );
  const badRes = await client.nextMessage();
  assert.equal(badRes.requestId, 'req-bad');
  assert.equal(badRes.success, false);
  assert.equal(badRes.error.code, 'INVALID_COMMAND');

  // Valid playback action reports BROWSER_NOT_CONNECTED when no CDP browser is running
  client.send(
    JSON.stringify({
      type: 'command',
      requestId: 'req-play',
      action: 'play_pause'
    })
  );
  const playRes = await client.nextMessage();
  assert.equal(playRes.requestId, 'req-play');
  assert.equal(playRes.success, false);
  assert.equal(playRes.error.code, 'BROWSER_NOT_CONNECTED');

  client.close();
  await client.waitForClose();

  // 2. PIN authentication returns token for future reconnects
  const pinClient = await openWsClient(wsUrl);
  await pinClient.nextMessage();
  pinClient.send(
    JSON.stringify({
      type: 'auth',
      pin: details.pin,
      deviceName: 'Galaxy Test'
    })
  );
  const pinAuth = await pinClient.nextMessage();
  assert.equal(pinAuth.success, true);
  assert.equal(pinAuth.authMethod, 'pin');
  assert.equal(pinAuth.token, details.token);
  pinClient.close();
  await pinClient.waitForClose();

  // 3. Invalid token is rejected and socket closed with 4001
  const badClient = await openWsClient(wsUrl);
  await badClient.nextMessage();
  badClient.send(
    JSON.stringify({
      type: 'auth',
      token: 'wrong-token-value'
    })
  );
  const badAuth = await badClient.nextMessage();
  assert.equal(badAuth.success, false);
  assert.equal(badAuth.code, 'AUTH_INVALID_CREDENTIALS');
  const closedBad = await badClient.waitForClose();
  assert.equal(closedBad.code, 4001);

  // 4. Unauthenticated client times out and closes with 4002
  const idleClient = await openWsClient(wsUrl);
  await idleClient.nextMessage();
  const timeoutMsg = await idleClient.nextMessage(1500);
  assert.equal(timeoutMsg.code, 'AUTH_TIMEOUT');
  const closedIdle = await idleClient.waitForClose();
  assert.equal(closedIdle.code, 4002);
});

test('LAN UDP discovery responds with server metadata without exposing secrets', async (t) => {
  const server = await createDesktopServer({
    port: 0,
    discoveryPort: 0,
    host: '127.0.0.1'
  });

  t.after(async () => {
    await server.stop();
  });

  const details = await server.getPairingDetails();
  assert.ok(details.discoveryPort > 0);

  const responseJson = await new Promise((resolve, reject) => {
    const client = dgram.createSocket('udp4');
    const timer = setTimeout(() => {
      client.close();
      reject(new Error('Timed out waiting for UDP discovery reply'));
    }, 2500);

    client.on('message', (msg) => {
      clearTimeout(timer);
      client.close();
      resolve(JSON.parse(msg.toString('utf8')));
    });

    const packet = Buffer.from(DISCOVERY_MAGIC, 'utf8');
    client.send(packet, 0, packet.length, details.discoveryPort, '127.0.0.1', (err) => {
      if (err) {
        clearTimeout(timer);
        client.close();
        reject(err);
      }
    });
  });

  assert.equal(responseJson.app, 'youtube-remote');
  assert.equal(responseJson.port, details.port);
  assert.equal(responseJson.serverName, details.serverName);
  assert.equal(responseJson.token, undefined);
  assert.equal(responseJson.pin, undefined);
});
