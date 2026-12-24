# CashFolio

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/featureGraphic.png" alt="CashFolio — Private Personal Finance, Budgets & Bank Sync" width="760" />
</p>

**Private, local-first personal finance, banking & portfolio tracking for Android.**

CashFolio keeps your entire financial life in an **encrypted on-device vault** — with zero cloud accounts, zero telemetry, zero ads, and full control over your data. Built with Kotlin & Jetpack Compose (`android/`) on top of the platform-independent Rust core (`core/girocrab-core/`, based on [`girocrab-core`](https://github.com/GiroCrab/GiroCrab)).

## Screenshots

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1-Dashboard.png" alt="Dashboard" width="18%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2-Statistics.png" alt="Statistics" width="18%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3-BudgetAnalysis.png" alt="Budget Analysis" width="18%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4-Planning.png" alt="Planning" width="18%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5-Portfolio.png" alt="ETF Portfolio" width="18%" />
</p>

---

## Highlights

- **100% On-Device AES-256 SQLCipher Vault** — Your accounts, transactions, splits, budgets, and portfolio holdings are stored locally in a SQLCipher-encrypted SQLite database unlocked via passphrase or Android Biometrics. Nothing leaves your phone unless you explicitly initiate a sync or export.
- **Zero Telemetry & Zero Cloud** — No user accounts, no proprietary sync servers, no analytics SDKs, no ad networks, and no crash reporters.
- **Direct Bank Sync (FinTS 3.0 & Enable Banking PSD2)** — Connect directly from your device to German/European banks via **FinTS 3.0 / HBCI** or **Enable Banking PSD2** without routing credentials through a third-party cloud backend.
- **Live & Historical ETF / Stock Portfolio Tracking** — Track positions, buy/sell trades, dividends, cost basis, and historical performance charts with anonymous ticker/ISIN quote lookups (Yahoo Finance & OpenFIGI).
- **Statistics & Budgets** — Interactive breakdowns across **Balance, Outlook, Cash Flow, Spending, Credit, Reports, and Portfolio** with smooth monotone charts, neutral-transfer exclusion, split-transaction expansion, multi-level category trees, and recurring budgets.
- **Smart On-Device Auto-Categorizer** — Rule-based and history-aware local categorization that learns from your past bookings entirely offline.
- **1-Click Migration from Wallet by BudgetBakers** — Import your full history in minutes either via a one-time **BudgetBakers API token** (used in-memory only and never stored) or **multi-account CSV export**.

---

## Building from Source

### Prerequisites

- **JDK 21** (required for Gradle 8.x; set `JAVA_HOME` if your system defaults to another JDK)
- **Android SDK** (API 35, `minSdk 26`) and **Android NDK** (`ANDROID_NDK_HOME`)
- **Rust toolchain** (`rustup`) and **`cargo-ndk`** (`cargo install cargo-ndk`)

### 1. Build the Rust Core (`libgirocrab_core.so`) & UniFFI Bindings

From the repository root:

```bash
# Release build for Android ABIs (arm64-v8a, armeabi-v7a, x86_64) + UniFFI Kotlin bindings
scripts/build-rust-android.sh

# Or target specific ABIs only:
scripts/build-rust-android.sh --abi arm64-v8a --abi armeabi-v7a
```

#### FinTS 3.0 Product Registration ID (`FINTS_PRODUCT_ID`)

FinTS 3.0 banking connections require a DK-registered FinTS Product ID. For official releases, `FINTS_PRODUCT_ID` is injected as an environment variable at build time and **is never committed to git**:

```bash
FINTS_PRODUCT_ID="YOUR_FINTS_PRODUCT_ID" \
  scripts/build-rust-android.sh --abi arm64-v8a --abi armeabi-v7a
```

Community and self-hosted builds without a registered ID compile cleanly and retain full offline vault, CSV/BudgetBakers import, Enable Banking PSD2, budgeting, statistics, and portfolio functionality.

### 2. Build the Android App

From `android/`:

```bash
# Release APK (GitHub Releases / IzzyOnDroid)
./gradlew assembleRelease

# Google Play release App Bundle (.aab)
./gradlew bundleRelease
```

> **Tip (Linux with JDK 25+ installed):** Prefix Gradle commands with `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64` if your default system Java is newer than JDK 21.

For signed release builds, provide a local (gitignored) `android/keystore.properties` — see [`RELEASE_CHECKLIST.md`](RELEASE_CHECKLIST.md) for the full signing and publishing workflow.

---

## Privacy

CashFolio collects **zero** personal or usage data. Read the full [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md) for details on local encryption and user-initiated network connections.

---

## License & Attribution

CashFolio is free and open-source software licensed under the **GNU General Public License v3.0 or later (GPL-3.0-or-later)**.

- **Core Engine**: Built on [`girocrab-core`](https://github.com/GiroCrab/GiroCrab), licensed under GPL-3.0-or-later.
- **Third-Party Libraries & Notices**: See [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for the full list of open-source dependencies and their licenses.
