# SetuLAN (`in.satishyadav.setulan`)

Native Android local-network file transfer app built with **Kotlin**, **Jetpack Compose (Material Design 3)**, **Coroutines**, **Ktor Server CIO**, **NsdManager mDNS**, and **ZXing Core**.

## Build Configuration

- **Package**: `in.satishyadav.setulan`
- **minSdk**: `29` (Android 10)
- **compileSdk / targetSdk**: `36` (Android 16)
- **Gradle**: Kotlin DSL (`build.gradle.kts`) with version catalog (`gradle/libs.versions.toml`)
- **Release Optimization**: R8 shrinking & obfuscation (`isMinifyEnabled = true`, `isShrinkResources = true`)

## Key Features Scaffolded

1. **Dual Theme System (2 Themes × Day/Night + Auto 6 AM–6 PM)**
   - **Dark Coffee & Latte** (Primary / Default)
   - **Slate Blue & Gray** (Secondary)
   - Supports **Auto** (6:00 AM–6:00 PM Day, 6:00 PM–6:00 AM Night), manual Day/Night toggle in the top bar, and a 2-theme selector sheet.
2. **Persistent Top App Bar**
   - `SetuLAN` title on the left
   - Theme palette selector, Day/Night toggle, Info (`i`) button, and a prominent terracotta/red **Close / Stop Session** power icon button that terminates active transfers, stops the Ktor server, unregisters mDNS, clears the allow-list, and clears the session PIN.
3. **Strict Two-Tab Layout**
   - Compact **Session Control Card** above the tabs: Start/Stop Sharing toggle, live status pill (`LAN Active • Auto-off 04:59`), local IP URL with Copy, crisp ZXing QR code, bold 4-digit PIN with Copy/Refresh, and nearby Android devices strip (`NsdManager` mDNS).
   - **Tab 1 — Download**: Active incoming transfer progress (speed MB/s, size, Cancel) and received files saved in `Downloads/SetuLAN/`.
   - **Tab 2 — Upload**: `+ Add Files` (`OpenMultipleDocuments`) and `+ Add Folder` (`OpenDocumentTree`), strict allow-list (Photos, Videos, PDFs, APKs, ZIPs, Folders, `.txt`), size chips, and remove (`X`) controls.
4. **Android Share Sheet Integration**
   - `ACTION_SEND` and `ACTION_SEND_MULTIPLE` intent filters for `image/*`, `video/*`, `application/pdf`, `application/zip`, `application/vnd.android.package-archive`, and `text/plain`.
   - Reads URIs via `IntentCompat`, queues allowed items into **Upload**, and switches to that tab automatically.
5. **1-to-1 Local LAN Transfer Engine (Zero Internet Required)**
   - **Foreground Service (`LanTransferService`)**: Persistent status notification (`Sharing active • 04:59 left`) with a `Stop` action; acquires `WifiLock` + partial `WakeLock` strictly while transfers are active.
   - **Inactivity Auto-Off**: 5-minute watchdog driven by `lastActivityTimestamp`, reset on every authenticated request, heartbeat, or streamed byte chunk.
   - **mDNS Peer Pairing**: `_setulan._tcp.` via `NsdManager` + `MulticastLock`; tap a nearby device to open a 4-digit PIN dialog calling `POST /api/pair` for an in-memory `SecureRandom` session token.
   - **OWASP-Aligned Hardening**: In-memory UUID allow-list (`Map<String, SharedItem>`), 5-attempt/30-second brute-force lockout, constant-time PIN/token compare, filename & subfolder sanitization, `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, strict CSP, and `usesCleartextTraffic="true"` for local LAN HTTP.
   - **Zero-RAM-Buffering Multi-GB Streaming**: 64 KB buffered downloads with HTTP `Range` (`206 Partial Content`), safe SAF subfolder browsing, on-the-fly `ZipOutputStream` folder downloads (no temp zip on disk), and streaming multipart uploads straight into `Downloads/SetuLAN/` via `MediaStore.Downloads`.
   - **Embedded Two-Tab Web Portal**: Self-contained HTML/CSS/JS themed in the active SetuLAN palette with PIN unlock screen, strict `Download` / `Upload` tabs, breadcrumb/Back folder navigation, drag-and-drop upload with live progress/cancel, and footer `Built by Satish Yadav • satishyadav.in`.
6. **About (`i`) Bottom Sheet**
   - Developer profile, experience, education, and clickable links (Website, Email, Phone/WhatsApp, LinkedIn).

## Opening & Building

Open this directory in **Android Studio** (JDK 17 + Android SDK 36 installed), let Gradle sync, and run a debug configuration. Release builds are configured with R8 rules in `app/proguard-rules.pro`.
