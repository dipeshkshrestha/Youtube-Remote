const statusBadge = document.getElementById('status-badge');
const errorBanner = document.getElementById('error-banner');
const hostInput = document.getElementById('phone-host');
const portInput = document.getElementById('phone-port');
const pinInput = document.getElementById('pairing-pin');
const pinHint = document.getElementById('pin-hint');
const connectBtn = document.getElementById('connect-btn');
const disconnectBtn = document.getElementById('disconnect-btn');
const tabCountEl = document.getElementById('tab-count');
const tabListEl = document.getElementById('tab-list');

let initializedInputs = false;

function renderState(state) {
  if (!state) return;

  if (!initializedInputs) {
    initializedInputs = true;
    hostInput.value = state.phoneHost || '';
    portInput.value = String(state.phonePort || 8765);
  }

  pinHint.textContent = state.hasSavedToken ? '(optional if already paired)' : '';

  const status = state.status || 'disconnected';
  statusBadge.className = `badge ${status}`;
  statusBadge.textContent =
    status === 'connected'
      ? 'Connected'
      : status === 'connecting'
      ? 'Connecting...'
      : status === 'error'
      ? 'Auth / Net Error'
      : 'Disconnected';

  if (state.error) {
    errorBanner.textContent = state.error;
    errorBanner.classList.remove('hidden');
  } else {
    errorBanner.classList.add('hidden');
  }

  disconnectBtn.classList.toggle('hidden', status === 'disconnected');
  connectBtn.textContent = status === 'connected' ? 'Reconnect' : 'Connect';

  const tabs = state.tabs || [];
  tabCountEl.textContent = String(tabs.length);
  tabListEl.textContent = '';

  if (tabs.length === 0) {
    const p = document.createElement('p');
    p.className = 'muted';
    p.textContent = 'Open any YouTube video tab in this browser.';
    tabListEl.appendChild(p);
    return;
  }

  for (const tab of tabs) {
    const item = document.createElement('div');
    item.className = `tab-item${tab.active ? ' active' : ''}`;
    item.addEventListener('click', () => {
      chrome.runtime.sendMessage({ type: 'SELECT_TAB', tabId: tab.tabId }, () => refresh());
    });

    const title = document.createElement('span');
    title.className = 'tab-title';
    title.textContent = tab.title;
    item.appendChild(title);

    if (tab.active) {
      const tag = document.createElement('span');
      tag.className = 'tab-tag';
      tag.textContent = 'ACTIVE';
      item.appendChild(tag);
    }
    tabListEl.appendChild(item);
  }
}

function refresh() {
  chrome.runtime.sendMessage({ type: 'GET_STATE' }, renderState);
}

connectBtn.addEventListener('click', () => {
  chrome.runtime.sendMessage(
    {
      type: 'CONNECT',
      host: hostInput.value.trim(),
      port: Number(portInput.value) || 8765,
      pin: pinInput.value.trim()
    },
    () => {
      setTimeout(refresh, 450);
    }
  );
});

disconnectBtn.addEventListener('click', () => {
  chrome.runtime.sendMessage({ type: 'DISCONNECT' }, () => refresh());
});

const tutorialBtn = document.getElementById('tutorial-btn');
if (tutorialBtn) {
  tutorialBtn.addEventListener('click', () => {
    chrome.tabs.create({ url: chrome.runtime.getURL('tutorial.html') });
  });
}

refresh();
setInterval(refresh, 1500);
