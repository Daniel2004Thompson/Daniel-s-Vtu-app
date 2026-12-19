const { app, BrowserWindow, protocol, net, shell } = require('electron');
const path = require('node:path');
const { pathToFileURL } = require('node:url');

const APP_SCHEME = 'app';
const APP_HOST = 'danielvtu';
const APP_URL = `${APP_SCHEME}://${APP_HOST}/index.html`;
const DIST_DIR = path.join(__dirname, 'dist');

// Serve the built web app over a privileged custom scheme so ES modules,
// fetch(), localStorage and secure-context APIs all behave like a real origin.
protocol.registerSchemesAsPrivileged([
  {
    scheme: APP_SCHEME,
    privileges: {
      standard: true,
      secure: true,
      supportFetchAPI: true,
      corsEnabled: true,
      stream: true,
    },
  },
]);

function resolveDistPath(pathname) {
  try {
    const decoded = decodeURIComponent(pathname || '/');
    const relative = decoded === '/' ? 'index.html' : decoded.replace(/^\/+/, '');
    const resolved = path.normalize(path.join(DIST_DIR, relative));
    if (resolved !== DIST_DIR && !resolved.startsWith(DIST_DIR + path.sep)) {
      return null;
    }
    return resolved;
  } catch {
    return null;
  }
}

function registerAppProtocol() {
  protocol.handle(APP_SCHEME, async (request) => {
    const { pathname } = new URL(request.url);
    const filePath = resolveDistPath(pathname);
    if (!filePath) {
      return new Response('Not found', { status: 404 });
    }
    const fileUrl = pathToFileURL(filePath).toString();
    try {
      return await net.fetch(fileUrl);
    } catch (error) {
      // Single-page app fallback for unknown non-asset routes.
      if (!path.extname(pathname)) {
        return net.fetch(pathToFileURL(path.join(DIST_DIR, 'index.html')).toString());
      }
      throw error;
    }
  });
}

function isExternalUrl(url) {
  return !url.startsWith(`${APP_SCHEME}://${APP_HOST}/`);
}

function openExternal(url) {
  if (/^(https?:|mailto:|tel:)/i.test(url)) {
    shell.openExternal(url).catch(() => {});
  }
}

function createWindow() {
  const win = new BrowserWindow({
    width: 1280,
    height: 860,
    minWidth: 960,
    minHeight: 620,
    title: 'Daniel VTU',
    backgroundColor: '#F7F9FC',
    autoHideMenuBar: true,
    webPreferences: {
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      spellcheck: false,
    },
  });

  win.webContents.setWindowOpenHandler(({ url }) => {
    openExternal(url);
    return { action: 'deny' };
  });

  win.webContents.on('will-navigate', (event, url) => {
    if (isExternalUrl(url)) {
      event.preventDefault();
      openExternal(url);
    }
  });

  win.loadURL(APP_URL);
}

const gotSingleInstanceLock = app.requestSingleInstanceLock();

if (!gotSingleInstanceLock) {
  app.quit();
} else {
  app.on('second-instance', () => {
    const [win] = BrowserWindow.getAllWindows();
    if (win) {
      if (win.isMinimized()) win.restore();
      win.focus();
    }
  });

  app.whenReady().then(() => {
    registerAppProtocol();
    createWindow();

    app.on('activate', () => {
      if (BrowserWindow.getAllWindows().length === 0) createWindow();
    });
  });

  app.on('window-all-closed', () => {
    if (process.platform !== 'darwin') app.quit();
  });
}
