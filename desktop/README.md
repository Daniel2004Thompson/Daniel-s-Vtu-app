# Daniel VTU Desktop (Windows)

Electronic shell around the Daniel VTU React web app (`../web`), packaged as a
Windows installer and portable `.exe` with **electron-builder**.

## How it works

- `main.cjs` serves `dist/` (a copy of `web/dist`) through a privileged
  `app://danielvtu` scheme, so ES modules, `fetch()`, `localStorage` and
  secure-context APIs work exactly like on the web.
- External links (`https://`, `mailto:`, `tel:`) open in the system browser.
- The workflow generates `build/icon.png` (512×512) from the Android app icon
  (`app/src/main/res/drawable/img_vtu_icon.jpg`); electron-builder picks it up
  automatically when present and falls back to the default icon otherwise.

## Local build (on Windows)

```bash
# 1. Build the web app
cd web
npm ci
npm run build

# 2. Copy it into the desktop shell
cd ..
mkdir -p desktop/dist
cp -R web/dist/. desktop/dist/

# 3. Install Electron deps and package
cd desktop
npm install
npm run dist
```

Outputs in `desktop/release/`:

- `Daniel-VTU-Setup-<version>.exe` (NSIS installer)
- `Daniel-VTU-<version>-portable.exe` (single-file portable executable)
