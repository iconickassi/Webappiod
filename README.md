# Aegis IDE — Sovereign Android & Samsung DeX Development Studio

Zero-trust, local-first AI coding IDE built for Samsung Galaxy phones and Samsung DeX — zero tracking, zero third-party cloud reliance, encrypted multi-account Git vault, local `.gguf` model switching, reusable stack boilerplate templates, SHA-256 cryptographic audit ledger, and automated 6-hour backups.

---

## Option 1 (Fastest): Download APK Directly from AI Studio & Install on Samsung

1. In Google AI Studio, open the **Settings / Export menu** and choose **Generate APK**.
2. Download the `.apk` file directly on your Samsung phone (or transfer it via Quick Share / USB / Proton Drive).
3. Tap the downloaded `.apk` file in Samsung **My Files**.
4. If prompted, allow **Install unknown apps** for Chrome / Samsung Internet / My Files, then tap **Install**.
5. Open **Aegis IDE** — **Zero-Touch Auto-Setup runs automatically** on first launch.

---

## Option 2: Upload to GitHub & Auto-Build Your Samsung APK

This repository includes an automated GitHub Actions build pipeline (`.github/workflows/build-samsung-apk.yml`). No laptop or Android Studio installation is required.

1. Push this project to a new GitHub repository (via AI Studio's **Push to GitHub** button or by uploading the exported ZIP).
2. GitHub Actions automatically starts **Build Samsung Installable APK** on push to `main` (takes ~3–5 minutes).
3. On your Samsung phone, open your GitHub repository → tap **Releases** → open **Aegis IDE — Latest Samsung APK** (or open the **Actions** tab → latest run → **Artifacts**).
4. Tap **`aegis-ide-samsung.apk`** to download it, then tap the downloaded file to install.

---

## What Auto-Configures Automatically on First Launch

The moment you open Aegis IDE on your Samsung phone, it automatically sets up a clean production environment with zero demo/test clutter:

- **Clean Production Workspace**: Provisions a single isolated Sovereign workspace (`Main Workspace`), 5 specialist AI agents, and 4 reusable boilerplate stack templates (Web Stack, Kotlin Clean Architecture, Python FastAPI, TypeScript/React).
- **Zero-Trust Air-Gap ON by Default**: All outbound network traffic is blocked and zero third-party integrations are enabled until you explicitly unlock them.
- **Full Behind-the-Scenes AI Thinking & Tracing**: Enabled out of the box with a verified Sequence `#1` SHA-256 Cryptographic Audit Ledger.
- **6-Hour Automatic Compressed Backups**: Scheduled automatically via Android WorkManager (survives phone reboots), exporting compressed `.zip` bundles of your audit ledger, AI thinking traces, and recent file changes.
- **Local `.gguf` Model Bridge**: Scans your private app vault (`aegis_runtime/models`) automatically on startup.

---

## Optional 1-Tap Setup Steps on Your Samsung Phone

1. **Link Your Samsung Backup Folder**: Go to **Enterprise → Thinking & 6h Backups → Pick Samsung Backup Folder** and choose any folder (e.g., `Documents/AegisBackups`).
2. **Load Local `.gguf` Models or `.py` Scripts**: Go to **Enterprise → AI Engine & .gguf/.py** to link your local `.gguf` folder or upload files directly — then switch models live from the Operator screen.
3. **Add Your Encrypted Git Accounts**: Go to **Enterprise → GitHub & Deploy → Add Account** (GitHub, GitLab, Gitea, Forgejo, Bitbucket, or custom Git). Tokens are sealed with Android Keystore AES-256-GCM and bound per project.
4. **Enable Vault Login Lock (Optional)**: Go to **Enterprise → Zero-Trust & LLM → Sovereign Vault Login & Lock** to set a local passphrase + Samsung Biometrics/PIN lock.
5. **Clean Factory Reset Anytime**: Go to **Enterprise → Zero-Trust & LLM → Reset Test Data to Clean Production Slate** to wipe any temporary testing data back to a spotless production state.
