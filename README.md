# Daniel VTU — Android Application

**Daniel VTU** is a native Android application built with **Kotlin** and **Jetpack Compose (Material Design 3)** for instant Airtime top-up, SME/CG Data bundles, Electricity token vending, Cable TV subscriptions (DStv, GOtv, StarTimes), Education exam PINs, and automated wallet funding via Permanent and Dynamic Virtual Accounts.

---

## Core Features

- **Instant VTU Services**:
  - **Airtime Top-Up**: Instant recharge for MTN, Airtel, Glo, and 9mobile with automatic 4-digit phone prefix network detection.
  - **Data Bundles**: SME, Corporate Gifting, and Direct data plans across all major Nigerian mobile networks.
  - **Cable TV Subscriptions**: Smartcard/IUC bouquet recharge for **DStv**, **GOtv**, and **StarTimes**.
  - **Electricity Bills**: Prepaid meter token and postpaid bill payment across major distribution companies (IKEDC, EKEDC, AEDC, IBEDC, PHED, KEDCO, etc.).
  - **Education PINs**: WAEC, NECO, NABTEB, and JAMB result/registration PINs.
- **Automated Wallet Funding**:
  - **Permanent Dedicated Virtual Account**: NIN-verified dedicated bank account (`Create-Permanent-Account`) that credits the user's wallet automatically upon bank transfer.
  - **Dynamic Virtual Account (`Wallet Topup`)**: On-demand temporary virtual account (`Create-Dynamic-Account`) generated for a specific top-up amount.
  - **Flutterwave Checkout**: Card and bank checkout (`flutterwave-payment`) with server-side verification.
- **Real-Time Wallet Synchronization**:
  - Subscribes to `public.users.wallet_balance` via **Supabase Realtime** (`postgresChangeFlow`) so balances update live without manual polling.
- **Developer Hub & API Keys**:
  - Per-user live API key generation and rotation (`Generate-api-key`), stored locally in Android Keystore `EncryptedSharedPreferences` (`AES-256-GCM`) and synchronized with `public.api_clients`.
- **Account Security & Customer Support**:
  - 4-digit Transaction PIN & Biometric authentication (`BiometricPrompt`).
  - Direct WhatsApp chat and phone call links to customer support (`09162583986`).

---

## Architecture & Security Model

1. **Single Supabase Client (`SupabaseProvider.client`)**:
   - All authentication, Postgrest queries, Realtime subscriptions, and Edge Function calls share the single `SupabaseProvider.client` instance (`com.example.auth.SupabaseProvider`).
2. **Zero Third-Party Secrets in APK**:
   - The APK contains **only** the Supabase project URL and Supabase `anon` key.
   - All private keys (`FLUTTERWAVE_SECRET_KEY`, `FLUTTERWAVE_ENCRYPTION_KEY`, `GSUBZ_API_KEY`, `SUPABASE_SERVICE_ROLE_KEY`, webhook hashes) reside strictly in **Supabase Edge Function Secrets** on the backend and are never read into `BuildConfig` or compiled into the APK.
3. **Ktor POST Edge Function Routing**:
   - The app never calls Flutterwave or GSubz directly. Every external operation is sent via **Ktor `POST`** to `/functions/v1/<name>` (`SupabaseProvider.postEdgeFunction`) authenticated with the logged-in user's session access token (`Authorization: Bearer <access_token>`).
4. **Local Encryption & Anti-Tamper Hardening**:
   - Sensitive local preferences (session tokens, PINs, per-user developer API keys) are encrypted using Android Keystore `EncryptedSharedPreferences` (`AES256_SIV` / `AES256_GCM`).
   - Runtime instrumentation checks in `SecurityVault` detect dynamic hooking frameworks (Frida, Xposed/LSPosed, Substrate) and enforce `FLAG_SECURE`.

---

## Supabase Edge Function Endpoints

All Edge Function requests are sent via Ktor `POST` to `https://yjymxdzdhvbdjramlipg.supabase.co/functions/v1/<name>`:

| Feature | Primary Edge Function URL | Fallback URL(s) |
| :--- | :--- | :--- |
| **GSubz VTU Purchases** | `/functions/v1/Gsubz-VTU-Services` | — |
| **Permanent Virtual Account (NIN)** | `/functions/v1/Create-Permanent-Account` | `/functions/v1/Create-Virtual-Account`, `/functions/v1/create-virtual-account` |
| **Dynamic Virtual Account (`Wallet Topup`)** | `/functions/v1/Create-Dynamic-Account` | `/functions/v1/create-dynamic-account` |
| **Developer API Key Generation** | `/functions/v1/Generate-api-key` | `/functions/v1/generate-api-key` |
| **Flutterwave Checkout & Verification** | `/functions/v1/flutterwave-payment` | — |
| **Account Deletion** | `/functions/v1/delete-user-account` | `/functions/v1/delete-account`, `/functions/v1/delete_user_account`, `/functions/v1/delete-user` |

---

## Project Structure

```text
├── app/
│   ├── build.gradle.kts                 # App module Gradle configuration (buildConfig = false, no embedded secrets)
│   ├── proguard-rules.pro               # R8/ProGuard obfuscation and log-stripping rules
│   └── src/
│       ├── main/
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt      # Entry point, navigation host, & runtime security checks
│       │   │   ├── auth/                # SupabaseProvider singleton & AuthRepository
│       │   │   ├── data/
│       │   │   │   ├── local/           # Room database (transactions, beneficiaries, user profiles)
│       │   │   │   ├── model/           # Domain & serialization models
│       │   │   │   ├── remote/          # Edge Function clients (GsubzVtuService, FlutterwaveEdgeServiceClient, VtuApiService)
│       │   │   │   └── repository/      # VtuRepository
│       │   │   ├── ui/
│       │   │   │   ├── components/      # Reusable Compose UI components & network selectors
│       │   │   │   ├── screens/         # App screens (Home, Airtime, Data, Bills, DynamicAccount, DevelopersForum, Profile, etc.)
│       │   │   │   ├── theme/           # Material 3 color scheme & typography
│       │   │   │   └── viewmodel/       # VtuViewModel
│       │   │   └── util/                # SecurityVault & SecureApiKeyStorage
│       │   ├── java/com/vtu/app/wallet/ # Realtime wallet observer, PermanentAccountFeature, & WalletNetworking
│       │   └── res/                     # Custom vector logos (MTN, Airtel, Glo, 9mobile, DStv, GOtv, StarTimes) & resources
│       └── test/                        # Robolectric & JVM unit tests
```

---

## Building & Running Tests

- **Assemble Debug APK**:
  ```bash
  gradle assembleDebug
  ```
- **Run Unit & Robolectric Tests**:
  ```bash
  gradle :app:testDebugUnitTest
  ```

---

## CI/CD — Automated Releases (APK + IPA + EXE)

The workflow [`.github/workflows/release.yml`](.github/workflows/release.yml) builds all three apps in parallel and publishes them together on a GitHub Release:

| Platform | Build method | Release asset |
| :--- | :--- | :--- |
| **Android** | Native Kotlin app (`./gradlew :app:assembleDebug` / `assembleRelease`) | `Daniel-VTU-<version>.apk` (or `-debug.apk`) |
| **iOS** | `web/` app wrapped with **Capacitor 8** (Swift Package Manager) and built with `xcodebuild` on `macos-latest` | `Daniel-VTU-<version>.ipa` (or `-unsigned.ipa`) |
| **Windows** | `web/` app wrapped with **Electron 45** and packaged by `electron-builder` on `windows-latest` | `Daniel-VTU-Setup-<version>.exe` (installer) and `Daniel-VTU-<version>-portable.exe` |

### Triggers

- Push to `main` / `master` — builds everything and creates/updates the release tagged `v<version>` (version read from `web/package.json`).
- Push a tag like `v6.0.1` — builds everything and publishes the release under that tag.
- Manual run from the **Actions** tab (`workflow_dispatch`).

### Optional signing secrets

The workflow runs without any secrets. Add these under **Settings → Secrets and variables → Actions** for production-signed builds:

| Secret | Purpose |
| :--- | :--- |
| `ANDROID_KEYSTORE_BASE64` | Base64 of `my-upload-key.jks` (key alias **must** be `upload`). If set with the two passwords below, the APK is built with `assembleRelease` instead of debug. |
| `ANDROID_STORE_PASSWORD` | Keystore password. |
| `ANDROID_KEY_PASSWORD` | Key password. |
| `IOS_CERT_P12_BASE64` | Base64 of an Apple signing certificate exported as `.p12` (e.g. *Apple Distribution*). |
| `IOS_CERT_PASSWORD` | Password for the `.p12`. |
| `IOS_PROVISIONING_PROFILE_BASE64` | Base64 of the `.mobileprovision` matching `com.danielvtu.app`. |
| `IOS_TEAM_ID` | Apple Developer Team ID. |

> **Note:** Without the iOS secrets, the workflow produces an **unsigned (ad-hoc signed) IPA**. It cannot be installed directly on a stock iPhone — re-sign it with your own Apple ID using a sideloading tool such as Sideloadly, AltStore, ESign or TrollStore. Provide the iOS secrets for a ready-to-install signed IPA. The Windows `.exe` is unsigned (SmartScreen may warn on first launch).

### Desktop app (local build)

See [`desktop/README.md`](desktop/README.md) — the Electron shell loads the built `web/` app via a privileged `app://` protocol and opens external links in the system browser.
