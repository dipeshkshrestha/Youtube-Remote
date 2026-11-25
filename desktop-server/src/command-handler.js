export const PROTOCOL_VERSION = '1.0.0';

export const PLAYBACK_ACTIONS = new Set([
  'play_pause',
  'play',
  'pause',
  'seek_forward',
  'seek_backward',
  'seek_to',
  'volume_up',
  'volume_down',
  'set_volume',
  'mute',
  'unmute',
  'next_video',
  'previous_video',
  'fullscreen',
  'set_playback_speed',
  'toggle_subtitles',
  'toggle_theater_mode',
  'search_youtube',
  'select_video',
  'get_player_status',
  'list_youtube_tabs',
  'select_youtube_tab',
  'get_chapters_and_queue'
]);

export const SYSTEM_ACTIONS = new Set([
  'ping',
  'get_server_status',
  'disconnect'
]);

export const SUPPORTED_ACTIONS = new Set([
  ...SYSTEM_ACTIONS,
  ...PLAYBACK_ACTIONS
]);

function isPlainObject(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value);
}

function validateActionParams(action, params) {
  if (params !== undefined && !isPlainObject(params)) {
    return 'Field "params" must be a JSON object when provided.';
  }
  const safeParams = params || {};

  switch (action) {
    case 'seek_to': {
      if (
        typeof safeParams.seconds !== 'number' ||
        !Number.isFinite(safeParams.seconds) ||
        safeParams.seconds < 0
      ) {
        return 'Action "seek_to" requires non-negative finite number "params.seconds".';
      }
      return null;
    }
    case 'seek_forward':
    case 'seek_backward': {
      if (
        safeParams.seconds !== undefined &&
        (typeof safeParams.seconds !== 'number' ||
          !Number.isFinite(safeParams.seconds) ||
          safeParams.seconds <= 0 ||
          safeParams.seconds > 3600)
      ) {
        return `Action "${action}" requires "params.seconds" between 0 and 3600 when provided.`;
      }
      return null;
    }
    case 'set_volume': {
      if (
        typeof safeParams.volume !== 'number' ||
        !Number.isFinite(safeParams.volume) ||
        safeParams.volume < 0 ||
        safeParams.volume > 100
      ) {
        return 'Action "set_volume" requires number "params.volume" between 0 and 100.';
      }
      return null;
    }
    case 'set_playback_speed': {
      if (
        typeof safeParams.speed !== 'number' ||
        !Number.isFinite(safeParams.speed) ||
        safeParams.speed < 0.25 ||
        safeParams.speed > 2.0
      ) {
        return 'Action "set_playback_speed" requires number "params.speed" between 0.25 and 2.0.';
      }
      return null;
    }
    case 'search_youtube': {
      if (
        typeof safeParams.query !== 'string' ||
        safeParams.query.trim().length === 0 ||
        safeParams.query.trim().length > 200
      ) {
        return 'Action "search_youtube" requires non-empty string "params.query" (max 200 chars).';
      }
      return null;
    }
    case 'select_video': {
      const hasUrl = typeof safeParams.url === 'string' && safeParams.url.trim().length > 0;
      const hasVideoId =
        typeof safeParams.videoId === 'string' && /^[a-zA-Z0-9_-]{6,20}$/.test(safeParams.videoId.trim());
      const hasIndex =
        typeof safeParams.index === 'number' &&
        Number.isInteger(safeParams.index) &&
        safeParams.index >= 0;
      if (!hasUrl && !hasVideoId && !hasIndex) {
        return 'Action "select_video" requires "params.videoId", "params.url", or non-negative integer "params.index".';
      }
      return null;
    }
    case 'select_youtube_tab': {
      if (typeof safeParams.tabId !== 'string' || safeParams.tabId.trim().length === 0) {
        return 'Action "select_youtube_tab" requires non-empty string "params.tabId".';
      }
      return null;
    }
    default:
      return null;
  }
}

export function validateCommandMessage(message) {
  if (!isPlainObject(message)) {
    return { valid: false, error: 'Command payload must be a JSON object.' };
  }

  if (message.type !== 'command') {
    return { valid: false, error: 'Message "type" must be "command".' };
  }

  if (
    typeof message.requestId !== 'string' ||
    message.requestId.trim().length === 0 ||
    message.requestId.length > 128
  ) {
    return {
      valid: false,
      error: 'Field "requestId" must be a non-empty string (max 128 chars).'
    };
  }

  if (typeof message.action !== 'string' || !SUPPORTED_ACTIONS.has(message.action)) {
    return {
      valid: false,
      error: `Unsupported or invalid action: "${String(message.action)}".`
    };
  }

  const paramError = validateActionParams(message.action, message.params);
  if (paramError) {
    return { valid: false, error: paramError };
  }

  return {
    valid: true,
    command: {
      type: 'command',
      requestId: message.requestId.trim(),
      action: message.action,
      params: isPlainObject(message.params) ? message.params : {}
    }
  };
}

export function buildCommandResponse({
  requestId = null,
  action = null,
  success,
  result = null,
  error = null
}) {
  return {
    type: 'response',
    requestId,
    success: Boolean(success),
    action,
    result,
    error
  };
}

export class CommandHandler {
  constructor({ serverName, getStatusSnapshot, browserController = null } = {}) {
    this.serverName = serverName || 'Desktop';
    this.getStatusSnapshot = getStatusSnapshot || (() => ({}));
    this.browserController = browserController;
  }

  setBrowserController(browserController) {
    this.browserController = browserController;
  }

  async handle(rawMessage, clientContext) {
    const validation = validateCommandMessage(rawMessage);
    if (!validation.valid) {
      return buildCommandResponse({
        requestId:
          rawMessage && typeof rawMessage.requestId === 'string'
            ? rawMessage.requestId
            : null,
        action:
          rawMessage && typeof rawMessage.action === 'string'
            ? rawMessage.action
            : null,
        success: false,
        error: {
          code: 'INVALID_COMMAND',
          message: validation.error
        }
      });
    }

    const { requestId, action, params } = validation.command;

    if (action === 'ping') {
      return buildCommandResponse({
        requestId,
        action,
        success: true,
        result: {
          pong: true,
          serverName: this.serverName,
          protocolVersion: PROTOCOL_VERSION,
          serverTime: new Date().toISOString()
        }
      });
    }

    if (action === 'get_server_status') {
      const snapshot = await this.getStatusSnapshot();
      return buildCommandResponse({
        requestId,
        action,
        success: true,
        result: snapshot
      });
    }

    if (action === 'disconnect') {
      if (typeof clientContext?.requestDisconnect === 'function') {
        setTimeout(() => clientContext.requestDisconnect(), 25);
      }
      return buildCommandResponse({
        requestId,
        action,
        success: true,
        result: { disconnecting: true }
      });
    }

    if (!this.browserController) {
      return buildCommandResponse({
        requestId,
        action,
        success: false,
        error: {
          code: 'BROWSER_CONTROLLER_UNAVAILABLE',
          message:
            'Browser and YouTube controller is not attached yet (implemented in Phase 2/3).'
        }
      });
    }

    try {
      const result = await this.browserController.execute(action, params);
      return buildCommandResponse({
        requestId,
        action,
        success: true,
        result
      });
    } catch (err) {
      return buildCommandResponse({
        requestId,
        action,
        success: false,
        error: {
          code: err.code || 'COMMAND_EXECUTION_FAILED',
          message: err.message || 'Command execution failed.'
        }
      });
    }
  }
}
