# 🦎 GeckoTap — Scan. Tap. Pay.

[![Download APK](https://img.shields.io/badge/Download_APK-GitHub_Releases-14F195?style=for-the-badge)](https://github.com/rizkyrakhman23/geckotap-seeker/releases/latest)
[![Data by CoinGecko API](https://img.shields.io/badge/Data_by-CoinGecko_API-8DC63F?style=for-the-badge)](https://www.coingecko.com/en/api)
[![Solana Mobile Seeker](https://img.shields.io/badge/Solana_Mobile-Seeker_Connect_0.2.0-9945FF?style=for-the-badge)](https://docs.solanamobile.com/)

**GeckoTap** is a native Android Seeker-first Solana Pay POS and token safety scanner built directly on top of the official Solana Mobile `kotlin-compose-minimal` starter template (`com.geckotap_seeker`).

Built for the **Superteam Earn × CoinGecko API "Long Tail Hackathon"** — Track: **Seeker Mobile Apps on Solana**.

- **Installable Universal APK (Android 8.0 API 26 – Android 15+, ARM64/ARMv7/x86_64):** [Download Latest `GeckoTap-v1.0.apk` from GitHub Releases](https://github.com/rizkyrakhman23/geckotap-seeker/releases/latest)
- **Attribution:** **Data by CoinGecko API** — visible on every screen, safety receipt, and POS footer.
- **Universal Device Compatibility:** Full `WindowInsets` (`statusBarsPadding`, `navigationBarsPadding`, `imePadding`), `forceDarkAllowed=false` (prevents MIUI/XOS/ColorOS from inverting Solana Pay QR codes), horizontally scrollable chips, and graceful degradation on devices without NFC or Camera.

## What it does

| Tab | What it does |
|---|---|
| **1 · Scan Lens** | CameraX + ML Kit QR scanner. Point at any Solana QR / mint and get a live safety audit (0–100, SAFE / CAUTION / DANGER) from GeckoTerminal top pools, with liquidity, 24h volume and wash-trade forensics. DANGER locks the MWA Verify CTA red and fires a danger haptic. Quick-test chips: `JUP Verified`, `BONK Live`, `⚠️ Thin Rug Trap` (deterministic demo). |
| **2 · NFC Pay** | QRIS-style crypto POS. Enter fiat (IDR ↔ USD toggle, $5 / $15 / Rp 50K / Rp 100K pills), pick SOL / USDC / JUP / BONK, get a live CoinGecko conversion and a ZXing Solana Pay QR + pulsing NFC radar. Tap-write / read an NFC tag, then **Sign Payment Intent via Seeker Connect** — signing proves the intent, it does not move funds. |
| **3 · Pocket Radar** | Live trending Solana long-tail pools from CoinGecko Onchain (GeckoTerminal), with DEX badge, liquidity and 24h %. Bell per row + "Fire Live Push Alert" fires a real Android status-bar notification (deep-links back to Radar). |
| **4 · Wallet** | Gradient Seeker identity card, live Devnet SOL balance, official `SeekerConnectButton`, **Sign Verification Proof** via `seekerConnect.signMessages` with a Base58 signature receipt, Disconnect, and a **Seeker Genesis / SKR Perks** badge (SGT group mint + SKR mint checked via `getTokenAccountsByOwner` on Mainnet — perks unlock live 10s auto-refresh). |

## How CoinGecko API is used

Zero API keys are bundled in the APK or committed to git. All calls use public, unauthenticated endpoints (OkHttp + `org.json`, no serialization plugin):

1. **Fiat / token prices (USD + IDR)** — CoinGecko `simple/price`
   `https://api.coingecko.com/api/v3/simple/price?ids=solana,usd-coin,jupiter-exchange-solana,bonk,dogwifcoin&vs_currencies=usd,idr&include_24hr_change=true`
2. **Token security & top pools** — GeckoTerminal Onchain
   `https://api.geckoterminal.com/api/v2/networks/solana/tokens/{mint}?include=top_pools`
3. **Trending long-tail pools** — GeckoTerminal Onchain
   `https://api.geckoterminal.com/api/v2/networks/solana/trending_pools?page=1`

**Attribution:** a sleek "Data by CoinGecko API" pill is visible on every screen (top bar, Scan sheet, NFC receipt, Radar footer).

**Graceful fallback:** every fetch is live-first (`● LIVE CoinGecko API`). On HTTP 429, timeout or offline, the app seamlessly shows cached reference data labelled `CACHED REF` — it never crashes during judging.

**Optional (judge only):** Settings (gear icon) lets you enter a custom proxy base URL or a CoinGecko Analyst key (`x-cg-pro-api-key` header). Both are saved **only in Android SharedPreferences on that device**. See `proxy/cloudflare-worker.js` (~40 lines) for a server-side proxy template so a key never ships in the APK. Default: no setup required.

## How Solana Mobile is used

Built on the official template — package `com.geckotap_seeker`, Gradle 9.7.1, Java 21, AGP 9.3.2, Kotlin 2.4.10, Compose BOM 2026.08.00, `compileSdk 37`, `minSdk 26`, `seeker-connect 0.2.0` / `seeker-connect-compose 0.2.0` — **unchanged**.

`MainViewModel` preserves the template's `SeekerConnect` setup (`SeekerConnect`, `SeekerConnectConfig`, `MwaSeekerLink`, `SharedPreferencesAuthorizationCache`, `SeekerConnectDialogs`) with identity `DappIdentity("GeckoTap", "https://rizkyrakhman23.github.io", "favicon.ico")`, chain `solana:devnet`. Real wallet `connect`, `signMessages`, `disconnect` and `restore` work natively with Seeker Connect / Phantom Android / Solana Fake Wallet. `MainActivity` keeps `SeekerConnectDialogs(viewModel.dialogs)` and the official `SeekerConnectButton`.

Solana RPC (`data/SolanaRpcClient.kt`, OkHttp JSON-RPC) checks the live Devnet SOL balance (`getBalance`) and Mainnet SPL accounts (`getTokenAccountsByOwner`) for SKR (`SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3`) and the SGT group mint (`GT22s89nU4iWFkNXj1Bw6uYhJJWDRPpShHt4Bk8f99Te`). SGT is a Token-2022 group NFT, so a plain mint filter cannot definitively detect group members — the app says so honestly in the UI instead of faking a verdict.

## Phone-Only Hardware Features (Camera, NFC, Haptics, Push Alerts)

- **Camera:** CameraX + ML Kit barcode scanning (QR only) with neon corner brackets and an animated scan laser. Works on Android 11–15; mint paste works with no camera at all.
- **NFC:** Null-safe `NfcAdapter.getDefaultAdapter()` + foreground dispatch in `MainActivity` (`onResume` / `onPause` / `onNewIntent`) to write/read Solana Pay NDEF URI records. Devices/emulators without NFC get graceful QR-only mode.
- **Haptics:** API-safe helper in `hardware/DeviceHardwareManager.kt` — `VibratorManager` on API 31+, legacy `Vibrator` on Android 11 (API 30). `vibrateDanger` / `vibrateSuccess` / `vibrateTick`, zero crashes.
- **Push alerts:** High-importance `NotificationChannel` created on startup; `POST_NOTIFICATIONS` is requested at runtime only on API 33+. "Fire Live Push Alert" sends a real status-bar notification with a PendingIntent deep-link back to Radar.
- **QR:** ZXing-generated Solana Pay QR bitmaps (`solana:<addr>?amount=…&spl-token=…`).

## Architecture

```
app/src/main/java/com/geckotap_seeker/
  MainActivity.kt            # 4-tab UI, NFC dispatch, notification channel, Settings dialog
  MainViewModel.kt           # SeekerConnect (preserved) + prices / trending / audit / balance / perks
  data/CoinGeckoRepository.kt   # OkHttp CoinGecko + GeckoTerminal, cached fallback
  data/SolanaRpcClient.kt       # OkHttp JSON-RPC getBalance + getTokenAccountsByOwner
  domain/TokenSafetyEngine.kt   # Pure Kotlin: Base58, Solana Pay URIs, safety scoring, fiat→crypto
  hardware/DeviceHardwareManager.kt  # Haptics, notifications, ZXing QR, NFC NDEF
  ui/theme/                  # Seeker Obsidian x CoinGecko Neon dark theme (tnum numerals)
  ui/components/CommonComponents.kt  # Floating pill nav, attribution pill, gauge, glass card, radar
  ui/screens/                # ScanLensScreen, NfcPayScreen, PocketRadarScreen, WalletSeekerScreen
```

Design system: Deep Obsidian `#060A12`, Glass `#0E1626` / border `#1E293B`, Solana Emerald `#14F195`, Purple `#9945FF`, Amber `#F59E0B`, Crimson `#EF4444`, CoinGecko Lime `#8DC63F`. Tabular numerals (`tnum`) for all prices/balances/percentages, 16dp padding, 18dp corners, primary actions in the bottom third (one-handed thumb zone).

## Setup

```bash
# Requirements: JDK 21, Android SDK (compileSdk 37), Android Studio or CLI
git clone <this-repo>
cd geckotap-seeker
./gradlew testDebugUnitTest assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Install on a Seeker / Android phone (or emulator for QR-only mode), open the app, connect a wallet on the Wallet tab, and try: Scan → `JUP Verified`, Pay → `Rp 50K` in SOL, Radar → bell icon.

No API key, no account, no setup is needed for the default public endpoints.

## Tests

`app/src/test/java/com/geckotap_seeker/TokenSafetyEngineTest.kt` — 11 deterministic JUnit 4 tests: Base58 validation, verified-mint registry, Solana Pay URI build/parse round-trip, IDR/USD → SOL conversion, SAFE vs DANGER wash-trade rug scoring, formatting.

```bash
./gradlew testDebugUnitTest
```

## APK download

Every push to `main` builds in GitHub Actions (`.github/workflows/build-apk.yml`: JDK 21 Temurin, `./gradlew testDebugUnitTest assembleDebug`) and publishes a Release attaching **`GeckoTap-v1.0.apk`** (also uploaded as a workflow artifact as `app-debug.apk`).

## License

MIT — Copyright (c) 2026 Rizky Suhamdi Rakhman. See `LICENSE`.
