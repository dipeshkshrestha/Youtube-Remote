import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

function getWindowsCandidates(env) {
  const winPath = path.win32;
  const programFiles = env.PROGRAMFILES || 'C:\\Program Files';
  const programFilesX86 = env['PROGRAMFILES(X86)'] || 'C:\\Program Files (x86)';
  const localAppData =
    env.LOCALAPPDATA || winPath.join(os.homedir(), 'AppData', 'Local');

  return [
    {
      id: 'edge',
      name: 'Microsoft Edge',
      paths: [
        winPath.join(programFilesX86, 'Microsoft', 'Edge', 'Application', 'msedge.exe'),
        winPath.join(programFiles, 'Microsoft', 'Edge', 'Application', 'msedge.exe'),
        winPath.join(localAppData, 'Microsoft', 'Edge', 'Application', 'msedge.exe')
      ]
    },
    {
      id: 'chrome',
      name: 'Google Chrome',
      paths: [
        winPath.join(programFiles, 'Google', 'Chrome', 'Application', 'chrome.exe'),
        winPath.join(programFilesX86, 'Google', 'Chrome', 'Application', 'chrome.exe'),
        winPath.join(localAppData, 'Google', 'Chrome', 'Application', 'chrome.exe')
      ]
    }
  ];
}

function getDarwinCandidates() {
  return [
    {
      id: 'chrome',
      name: 'Google Chrome',
      paths: ['/Applications/Google Chrome.app/Contents/MacOS/Google Chrome']
    },
    {
      id: 'edge',
      name: 'Microsoft Edge',
      paths: ['/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge']
    }
  ];
}

function getLinuxCandidates() {
  return [
    {
      id: 'chrome',
      name: 'Google Chrome',
      paths: [
        '/usr/bin/google-chrome',
        '/usr/bin/google-chrome-stable',
        '/usr/bin/chromium',
        '/usr/bin/chromium-browser'
      ]
    },
    {
      id: 'edge',
      name: 'Microsoft Edge',
      paths: ['/usr/bin/microsoft-edge', '/usr/bin/microsoft-edge-stable']
    }
  ];
}

export function detectInstalledBrowsers({
  platform = process.platform,
  env = process.env,
  existsSync = fs.existsSync
} = {}) {
  let candidateGroups;
  if (platform === 'win32') {
    candidateGroups = getWindowsCandidates(env);
  } else if (platform === 'darwin') {
    candidateGroups = getDarwinCandidates();
  } else {
    candidateGroups = getLinuxCandidates();
  }

  const detected = [];
  for (const group of candidateGroups) {
    for (const candidatePath of group.paths) {
      if (candidatePath && existsSync(candidatePath)) {
        detected.push({
          id: group.id,
          name: group.name,
          executablePath: candidatePath
        });
        break;
      }
    }
  }

  return detected;
}

export function getDedicatedProfileDir(
  browserId,
  { platform = process.platform, env = process.env, homeDir = os.homedir() } = {}
) {
  const safeBrowserId = browserId === 'edge' ? 'edge' : 'chrome';
  if (platform === 'win32') {
    const winPath = path.win32;
    const localAppData =
      env.LOCALAPPDATA || winPath.join(homeDir, 'AppData', 'Local');
    return winPath.join(localAppData, 'YouTubeRemote', 'Profiles', safeBrowserId);
  }
  return path.join(homeDir, '.youtube-remote', 'profiles', safeBrowserId);
}
