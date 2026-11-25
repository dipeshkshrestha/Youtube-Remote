import WebSocket from 'ws';

async function fetchJsonWithTimeout(url, timeoutMs = 1500) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const response = await fetch(url, { signal: controller.signal });
    if (!response.ok) {
      throw new Error(`CDP HTTP ${response.status} from ${url}`);
    }
    return await response.json();
  } finally {
    clearTimeout(timer);
  }
}

export async function fetchCdpVersion(cdpPort, timeoutMs = 1500) {
  return fetchJsonWithTimeout(`http://127.0.0.1:${cdpPort}/json/version`, timeoutMs);
}

export async function fetchCdpTargets(cdpPort, timeoutMs = 1500) {
  const list = await fetchJsonWithTimeout(
    `http://127.0.0.1:${cdpPort}/json/list`,
    timeoutMs
  );
  return Array.isArray(list) ? list : [];
}

export async function activateCdpTarget(cdpPort, targetId, timeoutMs = 1500) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const url = `http://127.0.0.1:${cdpPort}/json/activate/${encodeURIComponent(targetId)}`;
    const response = await fetch(url, { signal: controller.signal });
    return response.ok;
  } finally {
    clearTimeout(timer);
  }
}

export class CdpTabSession {
  constructor(webSocketDebuggerUrl) {
    this.webSocketDebuggerUrl = webSocketDebuggerUrl;
    this.ws = null;
    this.nextCommandId = 1;
    this.pending = new Map();
  }

  isOpen() {
    return this.ws !== null && this.ws.readyState === WebSocket.OPEN;
  }

  async connect(timeoutMs = 3000) {
    if (this.isOpen()) {
      return;
    }

    const parsed = new URL(this.webSocketDebuggerUrl);
    if (
      parsed.protocol !== 'ws:' ||
      (parsed.hostname !== '127.0.0.1' && parsed.hostname !== 'localhost')
    ) {
      throw new Error('Refusing non-local CDP WebSocket debugger URL.');
    }

    await new Promise((resolve, reject) => {
      const ws = new WebSocket(this.webSocketDebuggerUrl);
      const timer = setTimeout(() => {
        ws.terminate();
        reject(new Error('Timed out connecting to browser tab CDP WebSocket.'));
      }, timeoutMs);

      ws.once('open', () => {
        clearTimeout(timer);
        this.ws = ws;
        resolve();
      });

      ws.once('error', (err) => {
        clearTimeout(timer);
        reject(err);
      });

      ws.on('message', (raw) => {
        let msg;
        try {
          msg = JSON.parse(raw.toString('utf8'));
        } catch {
          return;
        }
        if (typeof msg.id === 'number' && this.pending.has(msg.id)) {
          const entry = this.pending.get(msg.id);
          this.pending.delete(msg.id);
          clearTimeout(entry.timer);
          if (msg.error) {
            entry.reject(new Error(msg.error.message || 'CDP command failed'));
          } else {
            entry.resolve(msg.result);
          }
        }
      });

      ws.on('close', () => {
        this.ws = null;
        for (const entry of this.pending.values()) {
          clearTimeout(entry.timer);
          entry.reject(new Error('CDP tab session closed.'));
        }
        this.pending.clear();
      });
    });
  }

  async send(method, params = {}, timeoutMs = 4000) {
    if (!this.isOpen()) {
      await this.connect(timeoutMs);
    }

    const id = this.nextCommandId++;
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        this.pending.delete(id);
        reject(new Error(`CDP method "${method}" timed out after ${timeoutMs}ms.`));
      }, timeoutMs);

      this.pending.set(id, { resolve, reject, timer });
      this.ws.send(JSON.stringify({ id, method, params }), (err) => {
        if (err) {
          this.pending.delete(id);
          clearTimeout(timer);
          reject(err);
        }
      });
    });
  }

  async evaluate(
    expression,
    {
      awaitPromise = true,
      returnByValue = true,
      userGesture = true,
      timeoutMs = 5000
    } = {}
  ) {
    const response = await this.send(
      'Runtime.evaluate',
      {
        expression,
        awaitPromise,
        returnByValue,
        userGesture
      },
      timeoutMs
    );
    if (response?.exceptionDetails) {
      throw new Error(
        response.exceptionDetails.text || 'Script evaluation failed inside YouTube tab.'
      );
    }
    return response?.result?.value;
  }

  async navigate(url, timeoutMs = 8000) {
    const parsed = new URL(url);
    if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') {
      throw new Error('Only HTTP/HTTPS navigation URLs are allowed.');
    }
    await this.send('Page.enable', {}, timeoutMs).catch(() => {});
    return this.send('Page.navigate', { url: parsed.toString() }, timeoutMs);
  }

  async dispatchKey({ key, code, windowsVirtualKeyCode, modifiers = 0 }, timeoutMs = 3000) {
    const base = {
      key,
      code,
      windowsVirtualKeyCode,
      nativeVirtualKeyCode: windowsVirtualKeyCode,
      modifiers
    };
    await this.send('Input.dispatchKeyEvent', { ...base, type: 'rawKeyDown' }, timeoutMs);
    await this.send('Input.dispatchKeyEvent', { ...base, type: 'keyUp' }, timeoutMs);
  }

  async close() {
    if (!this.ws) {
      return;
    }
    const ws = this.ws;
    this.ws = null;
    await new Promise((resolve) => {
      if (ws.readyState === WebSocket.CLOSED) {
        resolve();
        return;
      }
      ws.once('close', () => resolve());
      ws.close();
    });
  }
}
